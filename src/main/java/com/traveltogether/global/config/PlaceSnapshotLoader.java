package com.traveltogether.global.config;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.zip.GZIPInputStream;

import javax.sql.DataSource;

import org.postgresql.PGConnection;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Fills an empty place table from the place snapshot (csv.gz made on the ingest machine) while the server starts,
 * after schema.sql / data.sql and before the API opens.
 * The snapshot is not in the repository: PLACE_SNAPSHOT_URL in .env points to it (file:/... or https://...).
 * Skipped when place already has rows or the URL is empty. The whole load is one transaction, so a failure
 * leaves place empty; it is logged and the next start tries again.
 * Snapshot columns: place_id, category_code, region_id, place_name, x, y, address, detail, image_url,
 * thumbnail_url, description, source, source_id. place_id and region_id are kept as they are (region IDs are
 * fixed by data.sql); the category ID is looked up by its code.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@DependsOnDatabaseInitialization
public class PlaceSnapshotLoader {

	private static final String CREATE_TEMP_SQL = """
			CREATE TEMP TABLE tmp_place_snapshot (
				place_id      BIGINT,
				category_code TEXT,
				region_id     BIGINT,
				place_name    TEXT,
				x             NUMERIC(10, 7),
				y             NUMERIC(10, 7),
				address       TEXT,
				detail        TEXT,
				image_url     TEXT,
				thumbnail_url TEXT,
				description   TEXT,
				source        TEXT,
				source_id     TEXT
			) ON COMMIT DROP
			""";

	private static final String COPY_SQL = "COPY tmp_place_snapshot FROM STDIN WITH (FORMAT csv, HEADER true)";

	private static final String INSERT_SQL = """
			INSERT INTO place (place_id, category_id, region_id, place_name, x, y, address, detail, image_url,
				thumbnail_url, description, source, source_id)
			SELECT s.place_id, c.category_id, s.region_id, s.place_name, s.x, s.y, s.address, s.detail, s.image_url,
				s.thumbnail_url, s.description, s.source, s.source_id
			FROM tmp_place_snapshot s
			JOIN category c ON c.code = s.category_code
			""";

	/** Inserted place_ids bypass the identity sequence, so the next generated ID would collide without this. */
	private static final String SYNC_SEQUENCE_SQL =
		"SELECT setval(pg_get_serial_sequence('place', 'place_id'), (SELECT max(place_id) FROM place))";

	private final JdbcTemplate jdbcTemplate;
	private final DataSource dataSource;
	private final ResourceLoader resourceLoader;

	@Value("${place.snapshot-url:}")
	private String snapshotUrl;

	@PostConstruct
	public void loadIfEmpty() {
		if (Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM place)", Boolean.class))) {
			log.info("Place snapshot load skipped: place already has rows");
			return;
		}
		if (snapshotUrl == null || snapshotUrl.isBlank()) {
			log.warn("Place snapshot load skipped: place is empty and PLACE_SNAPSHOT_URL is not set");
			return;
		}
		long start = System.currentTimeMillis();
		try {
			long loaded = load(resourceLoader.getResource(snapshotUrl));
			log.info("Place snapshot loaded: {} places from {} in {}s", loaded, snapshotUrl,
				(System.currentTimeMillis() - start) / 1000);
		} catch (IOException | SQLException | RuntimeException e) {
			log.warn("Place snapshot load failed, place stays empty and the next start tries again: url={}",
				snapshotUrl, e);
		}
	}

	/** Copies the snapshot into a temp table and moves it into place, all in one transaction. */
	private long load(Resource resource) throws IOException, SQLException {
		try (Connection connection = dataSource.getConnection()) {
			connection.setAutoCommit(false);
			try (Statement statement = connection.createStatement();
				 InputStream input = open(resource)) {
				statement.execute(CREATE_TEMP_SQL);
				long copied = connection.unwrap(PGConnection.class).getCopyAPI().copyIn(COPY_SQL, input);
				int inserted = statement.executeUpdate(INSERT_SQL);
				if (inserted != copied) {
					throw new IllegalStateException("Snapshot rows with an unknown category code: copied=" + copied
						+ " inserted=" + inserted);
				}
				statement.execute(SYNC_SEQUENCE_SQL);
				connection.commit();
				return inserted;
			} catch (IOException | SQLException | RuntimeException e) {
				connection.rollback();
				throw e;
			} finally {
				connection.setAutoCommit(true);
			}
		}
	}

	private InputStream open(Resource resource) throws IOException {
		InputStream input = resource.getInputStream();
		return resource.getFilename() != null && resource.getFilename().endsWith(".gz")
			? new GZIPInputStream(input, 1 << 16) : input;
	}
}
