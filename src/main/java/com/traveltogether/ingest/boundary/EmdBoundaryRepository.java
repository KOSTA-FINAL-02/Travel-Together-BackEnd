package com.traveltogether.ingest.boundary;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/**
 * emd_boundary: legal eup/myeon/dong boundaries (VWorld LSMD_ADM_SECT_UMD) in WGS84, used only to find the
 * region of a place from its coordinates. Needs PostGIS (compose.ingest.yml), so the table is made here and
 * not in schema.sql: databases without PostGIS (teammates, deployed servers) never touch it.
 */
@Repository
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ingest.auto-collect.enabled", havingValue = "true")
public class EmdBoundaryRepository {

	private static final String CREATE_SQL = """
			CREATE EXTENSION IF NOT EXISTS postgis;
			CREATE TABLE IF NOT EXISTS emd_boundary (
				emd_code VARCHAR(8)                       PRIMARY KEY,
				emd_name TEXT                             NOT NULL,
				geom     geometry(MultiPolygon, 4326)     NOT NULL
			);
			CREATE INDEX IF NOT EXISTS emd_boundary_geom_idx ON emd_boundary USING GIST (geom);
			""";

	/** WKB in EPSG:5186 (Korea 2000 / Central Belt 2010) -> valid MultiPolygon in WGS84. */
	private static final String INSERT_SQL = """
			INSERT INTO emd_boundary (emd_code, emd_name, geom)
			VALUES (?, ?, ST_Multi(ST_CollectionExtract(ST_MakeValid(
				ST_Transform(ST_GeomFromWKB(?, 5186), 4326)), 3)))
			ON CONFLICT (emd_code) DO NOTHING
			""";

	private final JdbcTemplate jdbcTemplate;

	/** Turns on PostGIS and makes emd_boundary if missing. */
	public void createTable() {
		jdbcTemplate.execute(CREATE_SQL);
	}

	/** @return true when emd_boundary exists (PostGIS turned on and loaded once) */
	public boolean exists() {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
			"SELECT to_regclass('emd_boundary') IS NOT NULL", Boolean.class));
	}

	public long count() {
		Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM emd_boundary", Long.class);
		return count == null ? 0 : count;
	}

	/** Empties the table (a reload replaces every boundary). */
	public void deleteAll() {
		jdbcTemplate.update("TRUNCATE emd_boundary");
	}

	/**
	 * @param rows boundaries of one SHP file
	 * @return rows inserted (a code already in the table is skipped)
	 */
	public int insert(List<EmdBoundaryRow> rows) {
		int[] counts = jdbcTemplate.batchUpdate(INSERT_SQL, new BatchPreparedStatementSetter() {
			@Override
			public void setValues(PreparedStatement ps, int i) throws SQLException {
				EmdBoundaryRow row = rows.get(i);
				ps.setString(1, row.emdCode());
				ps.setString(2, row.emdName());
				ps.setBytes(3, row.wkb());
			}

			@Override
			public int getBatchSize() {
				return rows.size();
			}
		});
		int inserted = 0;
		for (int count : counts) {
			inserted += Math.max(count, 0);
		}
		return inserted;
	}
}
