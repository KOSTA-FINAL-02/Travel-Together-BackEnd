package com.traveltogether.ingest.transform;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.traveltogether.place.enums.CategoryCode;

import lombok.RequiredArgsConstructor;

/**
 * Upserts the collect tables into place with INSERT ... SELECT, keyed by (source, source_id).
 * Running it again updates the same rows. Rows not selected any more are not deleted.
 * Writes place directly with SQL because of the row count (about 1.1 million); an exception to the
 * "other domains through their Service" rule, kept inside ingest.
 */
@Repository
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ingest.auto-collect.enabled", havingValue = "true")
public class PlaceTransformRepository {

	/**
	 * TourAPI content type -> category. 39 (restaurant) with lcls_systm2 FD05 (cafe / tea house) is CAFE.
	 * Rows without a name or coordinates are skipped.
	 */
	private static final String TOUR_API_SQL = """
			INSERT INTO place (
				category_id, place_name, x, y, address, image_url, thumbnail_url, source, source_id
			)
			SELECT c.category_id, left(t.title, 100), t.mapx::numeric, t.mapy::numeric,
				nullif(t.addr1, ''), nullif(t.firstimage, ''), nullif(t.firstimage2, ''), 'TOUR', t.contentid
			FROM tour_api_place t
			JOIN category c ON c.code = CASE
				WHEN t.contenttypeid IN ('12', '14') THEN 'TOUR'
				WHEN t.contenttypeid = '15' THEN 'FESTIVAL'
				WHEN t.contenttypeid = '28' THEN 'LEISURE'
				WHEN t.contenttypeid = '32' THEN 'LODGING'
				WHEN t.contenttypeid = '38' THEN 'SHOP'
				WHEN t.contenttypeid = '39' AND t.lcls_systm2 = 'FD05' THEN 'CAFE'
				WHEN t.contenttypeid = '39' THEN 'FOOD'
			END
			WHERE nullif(t.title, '') IS NOT NULL
				AND nullif(t.mapx, '')::numeric <> 0
				AND nullif(t.mapy, '')::numeric <> 0
			ON CONFLICT (source, source_id) DO UPDATE SET
				category_id = EXCLUDED.category_id,
				place_name = EXCLUDED.place_name,
				x = EXCLUDED.x,
				y = EXCLUDED.y,
				address = EXCLUDED.address,
				image_url = EXCLUDED.image_url,
				thumbnail_url = EXCLUDED.thumbnail_url,
				updated_at = now()
			""";

	/**
	 * VWorld category code (query_category) -> category through the VALUES list (%s).
	 * Codes not in the list are skipped. A row with the same name as a TourAPI place within
	 * 0.001 degrees (about 100 m) is skipped, so TourAPI wins. Address: road, else parcel.
	 */
	private static final String VWORLD_SQL = """
			INSERT INTO place (
				category_id, place_name, x, y, address, source, source_id
			)
			SELECT c.category_id, left(v.title, 100), v.point_x::numeric, v.point_y::numeric,
				coalesce(nullif(v.address_road, ''), nullif(v.address_parcel, '')), 'VWORLD', v.vworld_id
			FROM vworld_place v
			JOIN (VALUES %s) AS m (code, category_code) ON m.code = v.query_category
			JOIN category c ON c.code = m.category_code
			WHERE nullif(v.title, '') IS NOT NULL
				AND nullif(v.point_x, '')::numeric <> 0
				AND nullif(v.point_y, '')::numeric <> 0
				AND NOT EXISTS (
					SELECT 1
					FROM tour_api_place t
					WHERE t.title = v.title
						AND abs(nullif(t.mapx, '')::numeric - nullif(v.point_x, '')::numeric) < 0.001
						AND abs(nullif(t.mapy, '')::numeric - nullif(v.point_y, '')::numeric) < 0.001
				)
			ON CONFLICT (source, source_id) DO UPDATE SET
				category_id = EXCLUDED.category_id,
				place_name = EXCLUDED.place_name,
				x = EXCLUDED.x,
				y = EXCLUDED.y,
				address = EXCLUDED.address,
				updated_at = now()
			""";

	/** Legal-dong names for this transaction only. Dropped at commit. */
	private static final String CREATE_LEGAL_DONG_SQL = """
			CREATE TEMP TABLE IF NOT EXISTS tmp_legal_dong (
				code VARCHAR(10) PRIMARY KEY,
				name TEXT        NOT NULL
			) ON COMMIT DROP
			""";

	private static final String INSERT_LEGAL_DONG_SQL = "INSERT INTO tmp_legal_dong (code, name) VALUES (?, ?)";

	/** Boundaries split into small pieces (at most 256 points each), so point-in-polygon tests stay fast. */
	private static final String CREATE_BOUNDARY_PART_SQL = """
			DROP TABLE IF EXISTS tmp_emd_part;
			CREATE TEMP TABLE tmp_emd_part ON COMMIT DROP AS
			SELECT emd_code, ST_Subdivide(geom, 256) AS geom
			FROM emd_boundary;
			CREATE INDEX ON tmp_emd_part USING GIST (geom);
			ANALYZE tmp_emd_part;
			""";

	/**
	 * One row per place in tmp_place_region.
	 * Region by coordinates: the eup/myeon/dong boundary that holds the point (BOUNDARY); a point outside every
	 * boundary takes the nearest boundary within %d m (NEAR_BOUNDARY), e.g. a beach or a pier just off the line.
	 * The 10-digit code (emd_code + 00) is looked up in region_legal_dong: dong, then sigungu, then the city
	 * above a gu (41115 -> 41110).
	 * Sigungu by address, only to cross-check (addr_sgg): TourAPI l_dong code when it is a current code, else
	 * the address (VWorld parcel, else road, else TourAPI addr1) matched to a current sigungu name.
	 * mismatch: the two sigungu differ. A city in the address and one of its gu by coordinates is not a mismatch.
	 */
	private static final String MATCH_SQL = """
			DROP TABLE IF EXISTS tmp_place_region;
			CREATE TEMP TABLE tmp_place_region ON COMMIT DROP AS
			WITH sgg_code AS (
				SELECT left(code, 5) AS sgg, name
				FROM tmp_legal_dong
				WHERE right(code, 5) = '00000' AND right(code, 8) <> '00000000'
			),
			sgg_name AS (
				SELECT name, min(sgg) AS sgg
				FROM sgg_code
				GROUP BY name
			),
			src AS (
				SELECT p.place_id, p.source, p.source_id, p.place_name, p.x, p.y,
					ST_SetSRID(ST_MakePoint(p.x::float8, p.y::float8), 4326) AS pt,
					CASE
						WHEN length(t.l_dong_regn_cd) = 5 THEN t.l_dong_regn_cd
						WHEN length(t.l_dong_regn_cd || t.l_dong_signgu_cd) = 5
							THEN t.l_dong_regn_cd || t.l_dong_signgu_cd
					END AS tour_sgg,
					coalesce(nullif(v.address_parcel, ''), nullif(v.address_road, ''), nullif(t.addr1, '')) AS addr
				FROM place p
				LEFT JOIN tour_api_place t ON p.source = 'TOUR' AND t.contentid = p.source_id
				LEFT JOIN vworld_place v ON p.source = 'VWORLD' AND v.vworld_id = p.source_id
			),
			addr AS (
				SELECT s.*, coalesce(sc.sgg, s3.sgg, s2.sgg, s1.sgg) AS addr_sgg
				FROM src s
				LEFT JOIN sgg_code sc ON sc.sgg = s.tour_sgg
				LEFT JOIN sgg_name s3 ON s3.name = split_part(s.addr, ' ', 1) || ' ' || split_part(s.addr, ' ', 2)
					|| ' ' || split_part(s.addr, ' ', 3)
				LEFT JOIN sgg_name s2 ON s2.name = split_part(s.addr, ' ', 1) || ' ' || split_part(s.addr, ' ', 2)
				LEFT JOIN sgg_name s1 ON s1.name = split_part(s.addr, ' ', 1)
			),
			hit AS (
				SELECT a.*, h.emd_code AS in_code, n.emd_code AS near_code,
					ST_Distance(n.geom::geography, a.pt::geography) AS near_m
				FROM addr a
				LEFT JOIN LATERAL (
					SELECT e.emd_code
					FROM tmp_emd_part e
					WHERE ST_Intersects(e.geom, a.pt)
					LIMIT 1
				) h ON true
				LEFT JOIN LATERAL (
					SELECT e.emd_code, e.geom
					FROM tmp_emd_part e
					WHERE h.emd_code IS NULL
					ORDER BY e.geom <-> a.pt
					LIMIT 1
				) n ON true
			),
			coord AS (
				SELECT h.place_id, h.source, h.source_id, h.place_name, h.x, h.y, h.addr, h.addr_sgg,
					CASE
						WHEN h.in_code IS NOT NULL THEN h.in_code
						WHEN h.near_m <= %d THEN h.near_code
					END AS emd_code,
					CASE
						WHEN h.in_code IS NOT NULL THEN 'BOUNDARY'
						WHEN h.near_m <= %d THEN 'NEAR_BOUNDARY'
					END AS method
				FROM hit h
			)
			SELECT c.*, left(c.emd_code, 5) AS coord_sgg,
				coalesce(r1.region_id, r2.region_id, r3.region_id) AS region_id,
				c.addr_sgg IS NOT NULL AND c.emd_code IS NOT NULL AND c.addr_sgg <> left(c.emd_code, 5)
					AND NOT (right(c.addr_sgg, 1) = '0' AND left(c.addr_sgg, 4) = left(c.emd_code, 4)) AS mismatch
			FROM coord c
			LEFT JOIN region_legal_dong r1 ON r1.legal_dong_code = c.emd_code || '00'
			LEFT JOIN region_legal_dong r2 ON r2.legal_dong_code = left(c.emd_code, 5) || '00000'
			LEFT JOIN region_legal_dong r3 ON r3.legal_dong_code = left(c.emd_code, 4) || '000000';
			CREATE INDEX ON tmp_place_region (place_id);
			ANALYZE tmp_place_region;
			""";

	/**
	 * Why each place needs a look, set right after matching and kept through the fixes below:
	 * NEAR_BOUNDARY (outside every boundary, the nearest one within the limit was used), NO_REGION (no region:
	 * broken coordinates, North Korea, open sea, or a sigungu outside the region list), MISMATCH (sigungu by
	 * coordinates and by address differ). fix / fix_x / fix_y are filled by the fix steps.
	 */
	private static final String MARK_REASON_SQL = """
			ALTER TABLE tmp_place_region
				ADD COLUMN reason TEXT, ADD COLUMN fix TEXT, ADD COLUMN fix_x float8, ADD COLUMN fix_y float8;
			UPDATE tmp_place_region
			SET reason = concat_ws(';',
				CASE WHEN method = 'NEAR_BOUNDARY' THEN 'NEAR_BOUNDARY' END,
				CASE WHEN region_id IS NULL THEN 'NO_REGION' END,
				CASE WHEN mismatch THEN 'MISMATCH' END)
			WHERE method IS DISTINCT FROM 'BOUNDARY' OR region_id IS NULL OR mismatch;
			CREATE INDEX ON tmp_place_region (reason);
			""";

	/** Addresses of MISMATCH / NO_REGION places not yet looked up in the address API. */
	private static final String GEOCODE_TARGET_SQL = """
			SELECT DISTINCT r.addr
			FROM tmp_place_region r
			WHERE r.reason IS NOT NULL AND (r.mismatch OR r.region_id IS NULL) AND r.addr IS NOT NULL
				AND NOT EXISTS (SELECT 1 FROM geocode_cache g WHERE g.address = r.addr)
			ORDER BY r.addr
			""";

	private static final String INSERT_GEOCODE_SQL = """
			INSERT INTO geocode_cache (address, address_type, x, y)
			VALUES (?, ?, ?, ?)
			ON CONFLICT (address) DO NOTHING
			""";

	/**
	 * Real location from the address (geocode_cache) for MISMATCH / NO_REGION places. The boundary that holds it
	 * (or the nearest within %d m) decides: same sigungu as the coordinates -> KEPT (coordinates are right, only
	 * the TourAPI region code was wrong); otherwise -> GEOCODED, the place moves to the address location.
	 * A location outside every boundary (e.g. Dokdo) is left for the address sigungu step.
	 */
	private static final String GEOCODE_FIX_SQL = """
			WITH t AS (
				SELECT r.place_id, g.x::float8 AS gx, g.y::float8 AS gy,
					ST_SetSRID(ST_MakePoint(g.x::float8, g.y::float8), 4326) AS gpt
				FROM tmp_place_region r
				JOIN geocode_cache g ON g.address = r.addr
				WHERE r.reason IS NOT NULL AND (r.mismatch OR r.region_id IS NULL) AND g.x IS NOT NULL
			),
			h AS (
				SELECT t.*,
					coalesce(i.emd_code,
						CASE WHEN ST_Distance(n.geom::geography, t.gpt::geography) <= %d THEN n.emd_code END) AS gcode
				FROM t
				LEFT JOIN LATERAL (
					SELECT e.emd_code FROM tmp_emd_part e WHERE ST_Intersects(e.geom, t.gpt) LIMIT 1
				) i ON true
				LEFT JOIN LATERAL (
					SELECT e.emd_code, e.geom FROM tmp_emd_part e
					WHERE i.emd_code IS NULL
					ORDER BY e.geom <-> t.gpt
					LIMIT 1
				) n ON true
			)
			UPDATE tmp_place_region r
			SET fix = CASE WHEN left(h.gcode, 5) = r.coord_sgg THEN 'KEPT' ELSE 'GEOCODED' END,
				fix_x = CASE WHEN left(h.gcode, 5) = r.coord_sgg THEN NULL ELSE h.gx END,
				fix_y = CASE WHEN left(h.gcode, 5) = r.coord_sgg THEN NULL ELSE h.gy END,
				emd_code = CASE WHEN left(h.gcode, 5) = r.coord_sgg THEN r.emd_code ELSE h.gcode END,
				coord_sgg = left(h.gcode, 5)
			FROM h
			WHERE r.place_id = h.place_id AND h.gcode IS NOT NULL
			""";

	/** Region of the places moved to their address location: dong, then sigungu, then the city above a gu. */
	private static final String GEOCODE_REGION_SQL = """
			UPDATE tmp_place_region r
			SET region_id = f.region_id
			FROM (
				SELECT u.place_id, coalesce(r1.region_id, r2.region_id, r3.region_id) AS region_id
				FROM tmp_place_region u
				LEFT JOIN region_legal_dong r1 ON r1.legal_dong_code = u.emd_code || '00'
				LEFT JOIN region_legal_dong r2 ON r2.legal_dong_code = left(u.emd_code, 5) || '00000'
				LEFT JOIN region_legal_dong r3 ON r3.legal_dong_code = left(u.emd_code, 4) || '000000'
				WHERE u.fix = 'GEOCODED'
			) f
			WHERE r.place_id = f.place_id
			""";

	/** MISMATCH / NO_REGION places with an address that the address API did not find. */
	private static final String GEOCODE_FAIL_SQL = """
			UPDATE tmp_place_region r
			SET fix = 'GEOCODE_FAIL'
			WHERE r.reason IS NOT NULL AND (r.mismatch OR r.region_id IS NULL) AND r.addr IS NOT NULL AND r.fix IS NULL
				AND NOT EXISTS (SELECT 1 FROM geocode_cache g WHERE g.address = r.addr AND g.x IS NOT NULL)
			""";

	/**
	 * Places still without a region but with a sigungu in the address (ADDRESS_SGG), e.g. Dokdo (its polygon in the
	 * boundary data is drawn about 22 km off) or a lake / bridge far from the shore: the region of that sigungu.
	 * A sigungu split by dong (인천 영종구) takes the dong boundary of that sigungu nearest to the address location
	 * (else the coordinates).
	 */
	private static final String ADDRESS_SGG_SQL = """
			UPDATE tmp_place_region r
			SET region_id = f.region_id,
				fix = 'ADDRESS_SGG',
				emd_code = coalesce(f.near_code, r.emd_code)
			FROM (
				SELECT u.place_id, coalesce(r2.region_id, r3.region_id, rd.region_id) AS region_id, n.emd_code AS near_code
				FROM tmp_place_region u
				LEFT JOIN geocode_cache g ON g.address = u.addr AND g.x IS NOT NULL
				LEFT JOIN region_legal_dong r2 ON r2.legal_dong_code = u.addr_sgg || '00000'
				LEFT JOIN region_legal_dong r3 ON r3.legal_dong_code = left(u.addr_sgg, 4) || '000000'
				LEFT JOIN LATERAL (
					SELECT e.emd_code
					FROM tmp_emd_part e
					WHERE r2.region_id IS NULL AND r3.region_id IS NULL AND left(e.emd_code, 5) = u.addr_sgg
					ORDER BY e.geom <-> coalesce(ST_SetSRID(ST_MakePoint(g.x::float8, g.y::float8), 4326),
						ST_SetSRID(ST_MakePoint(u.x::float8, u.y::float8), 4326))
					LIMIT 1
				) n ON true
				LEFT JOIN region_legal_dong rd ON rd.legal_dong_code = n.emd_code || '00'
				WHERE u.region_id IS NULL AND u.addr_sgg IS NOT NULL
			) f
			WHERE r.place_id = f.place_id AND f.region_id IS NOT NULL
			""";

	/** Every place that needs a look, with the reason found at matching and what the fix steps did. */
	private static final String ISSUE_SQL = """
			SELECT r.source, r.source_id, r.place_name, r.reason, r.fix,
				r.x, r.y, r.fix_x, r.fix_y, r.addr,
				r.coord_sgg, cs.name AS coord_sgg_name, b.emd_name AS coord_emd_name,
				r.addr_sgg, an.name AS addr_sgg_name,
				r.region_id, rg.region_name
			FROM tmp_place_region r
			LEFT JOIN tmp_legal_dong cs ON cs.code = r.coord_sgg || '00000'
			LEFT JOIN emd_boundary b ON b.emd_code = r.emd_code
			LEFT JOIN tmp_legal_dong an ON an.code = r.addr_sgg || '00000'
			LEFT JOIN region rg ON rg.region_id = r.region_id
			WHERE r.reason IS NOT NULL
			ORDER BY r.reason, r.fix, r.source, r.source_id
			""";

	/** Column names of the issue CSV, in the order of ISSUE_SQL. region_id empty: deleted from place. */
	public static final List<String> ISSUE_COLUMNS = List.of(
		"source", "source_id", "place_name", "reason", "fix", "x", "y", "fixed_x", "fixed_y", "address",
		"coord_sgg", "coord_sgg_name", "coord_emd_name", "addr_sgg", "addr_sgg_name", "region_id", "region_name");

	private static final String FIX_COUNT_SQL = """
			SELECT fix, count(*) AS cnt
			FROM tmp_place_region
			WHERE fix IS NOT NULL
			GROUP BY fix
			""";

	/** Moves the GEOCODED places to their address location. */
	private static final String APPLY_COORD_SQL = """
			UPDATE place p
			SET x = r.fix_x::numeric(10, 7),
				y = r.fix_y::numeric(10, 7),
				updated_at = now()
			FROM tmp_place_region r
			WHERE p.place_id = r.place_id AND r.fix = 'GEOCODED'
				AND (p.x, p.y) IS DISTINCT FROM (r.fix_x::numeric(10, 7), r.fix_y::numeric(10, 7))
			""";

	/**
	 * Deletes the places left with no address and no region (mostly coordinates outside South Korea), unless
	 * another table points at them. Places with an address keep region_id NULL and stay in the issue CSV.
	 */
	private static final String DELETE_NO_REGION_SQL = """
			DELETE FROM place p
			USING tmp_place_region r
			WHERE p.place_id = r.place_id AND r.region_id IS NULL AND r.addr IS NULL
				AND NOT EXISTS (SELECT 1 FROM bookmark x WHERE x.place_id = p.place_id)
				AND NOT EXISTS (SELECT 1 FROM course_place x WHERE x.place_id = p.place_id)
				AND NOT EXISTS (SELECT 1 FROM review x WHERE x.place_id = p.place_id)
				AND NOT EXISTS (SELECT 1 FROM vote x WHERE x.place_id = p.place_id)
				AND NOT EXISTS (SELECT 1 FROM vote_option x WHERE x.place_id = p.place_id)
			""";

	/** Writes tmp_place_region to place. Places with no region get NULL. Only changed rows are written. */
	private static final String APPLY_REGION_SQL = """
			UPDATE place p
			SET region_id = r.region_id,
				updated_at = now()
			FROM tmp_place_region r
			WHERE p.place_id = r.place_id
				AND p.region_id IS DISTINCT FROM r.region_id
			""";

	private static final String METHOD_COUNT_SQL = """
			SELECT coalesce(method, 'NONE') AS method, count(*) AS cnt
			FROM tmp_place_region
			GROUP BY 1
			UNION ALL
			SELECT 'MISMATCH', count(*) FROM tmp_place_region WHERE mismatch
			UNION ALL
			SELECT 'NO_REGION', count(*) FROM tmp_place_region WHERE region_id IS NULL
			""";

	private static final String REGION_COUNT_SQL = "SELECT count(region_id) AS matched, count(*) AS total FROM place";

	private final JdbcTemplate jdbcTemplate;

	/** @return rows inserted or updated */
	public int upsertTourApi() {
		return jdbcTemplate.update(TOUR_API_SQL);
	}

	/**
	 * @param categoryByCode VWorld category code -> category to store. Codes left out are not transformed.
	 * @return rows inserted or updated
	 */
	public int upsertVworld(Map<String, CategoryCode> categoryByCode) {
		if (categoryByCode.isEmpty()) {
			return 0;
		}
		String values = String.join(", ", Collections.nCopies(categoryByCode.size(), "(?, ?)"));
		List<Object> args = new ArrayList<>();
		categoryByCode.forEach((code, category) -> {
			args.add(code);
			args.add(category.name());
		});
		return jdbcTemplate.update(VWORLD_SQL.formatted(values), args.toArray());
	}

	/**
	 * Loads the legal-dong names into tmp_legal_dong (sigungu names for the address cross-check). The region steps
	 * below must run in the same transaction, in order: {@link #matchRegions(int)}, {@link #markReasons()},
	 * {@link #fixRegions(int)}, {@link #writeIssues}, {@link #applyRegions()}, {@link #applyCoordinates()},
	 * {@link #deleteNoRegion()}.
	 *
	 * @param legalDongs rows of {code, name}
	 */
	public void loadLegalDongs(List<String[]> legalDongs) {
		jdbcTemplate.execute(CREATE_LEGAL_DONG_SQL);
		jdbcTemplate.update("TRUNCATE tmp_legal_dong");
		jdbcTemplate.batchUpdate(INSERT_LEGAL_DONG_SQL, new BatchPreparedStatementSetter() {
			@Override
			public void setValues(PreparedStatement ps, int i) throws SQLException {
				ps.setString(1, legalDongs.get(i)[0]);
				ps.setString(2, legalDongs.get(i)[1]);
			}

			@Override
			public int getBatchSize() {
				return legalDongs.size();
			}
		});
	}

	/**
	 * Fills tmp_place_region with the region of every place from its coordinates (emd_boundary).
	 *
	 * @param nearBoundaryMeters a point outside every boundary takes the nearest one within this distance
	 */
	public void matchRegions(int nearBoundaryMeters) {
		jdbcTemplate.execute(CREATE_BOUNDARY_PART_SQL);
		jdbcTemplate.execute(MATCH_SQL.formatted(nearBoundaryMeters, nearBoundaryMeters));
	}

	/** Sets reason on the places that need a look. Call right after {@link #matchRegions(int)}. */
	public void markReasons() {
		jdbcTemplate.execute(MARK_REASON_SQL);
	}

	/** @return addresses of MISMATCH / NO_REGION places not yet in geocode_cache */
	public List<String> findGeocodeTargets() {
		return jdbcTemplate.queryForList(GEOCODE_TARGET_SQL, String.class);
	}

	/**
	 * @param type  PARCEL or ROAD, null when not found
	 * @param coord {x, y}, null when not found
	 */
	public void saveGeocode(String address, String type, double[] coord) {
		jdbcTemplate.update(INSERT_GEOCODE_SQL, address, type,
			coord == null ? null : coord[0], coord == null ? null : coord[1]);
	}

	/**
	 * Fixes MISMATCH / NO_REGION places with the address location (KEPT / GEOCODED / GEOCODE_FAIL), then gives
	 * the places still without a region the region of their address sigungu (ADDRESS_SGG).
	 */
	public void fixRegions(int nearBoundaryMeters) {
		jdbcTemplate.update(GEOCODE_FIX_SQL.formatted(nearBoundaryMeters));
		jdbcTemplate.update(GEOCODE_REGION_SQL);
		jdbcTemplate.update(GEOCODE_FAIL_SQL);
		jdbcTemplate.update(ADDRESS_SGG_SQL);
	}

	/** @return fix (KEPT, GEOCODED, GEOCODE_FAIL, ADDRESS_SGG) -> places */
	public Map<String, Long> countFixes() {
		Map<String, Long> result = new LinkedHashMap<>();
		jdbcTemplate.query(FIX_COUNT_SQL, rs -> {
			result.put(rs.getString("fix"), rs.getLong("cnt"));
		});
		return result;
	}

	/**
	 * Hands every place that needs a look to the writer, one row at a time, as values in the order of
	 * {@link #ISSUE_COLUMNS} (null for an empty value).
	 *
	 * @return rows handed over
	 */
	public int writeIssues(Consumer<List<String>> writer) {
		int[] rows = {0};
		jdbcTemplate.query(ISSUE_SQL, rs -> {
			List<String> values = new ArrayList<>(ISSUE_COLUMNS.size());
			for (int i = 1; i <= ISSUE_COLUMNS.size(); i++) {
				values.add(rs.getString(i));
			}
			writer.accept(values);
			rows[0]++;
		});
		return rows[0];
	}

	/** @return places moved to their address location */
	public int applyCoordinates() {
		return jdbcTemplate.update(APPLY_COORD_SQL);
	}

	/** @return places deleted because they have no address and no region */
	public int deleteNoRegion() {
		return jdbcTemplate.update(DELETE_NO_REGION_SQL);
	}

	/** @return place rows whose region_id changed */
	public int applyRegions() {
		return jdbcTemplate.update(APPLY_REGION_SQL);
	}

	/** @return BOUNDARY, NEAR_BOUNDARY, NONE (no boundary), MISMATCH, NO_REGION -> places */
	public Map<String, Long> countRegionMethods() {
		Map<String, Long> result = new LinkedHashMap<>();
		jdbcTemplate.query(METHOD_COUNT_SQL, rs -> {
			result.put(rs.getString("method"), rs.getLong("cnt"));
		});
		return result;
	}

	/** @return {places with a region, all places} */
	public long[] countRegions() {
		return jdbcTemplate.queryForObject(REGION_COUNT_SQL,
			(rs, rowNum) -> new long[] {rs.getLong("matched"), rs.getLong("total")});
	}
}
