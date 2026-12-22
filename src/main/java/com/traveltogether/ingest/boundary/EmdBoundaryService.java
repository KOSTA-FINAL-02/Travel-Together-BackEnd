package com.traveltogether.ingest.boundary;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.geotools.api.feature.simple.SimpleFeature;
import org.geotools.data.shapefile.ShapefileDataStore;
import org.geotools.data.simple.SimpleFeatureIterator;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.WKBWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Loads the legal eup/myeon/dong boundaries into emd_boundary from the VWorld zips in ingest.boundary-dir
 * (행정구역_읍면동(법정동), https://www.vworld.kr/dtmk/dtmk_ntads_s002.do?svcCde=MK&dsId=30603, one zip per sido).
 * The zips stay outside the repository (license: no changes, no redistribution).
 * Only the zips of the newest month are read: an older zip of a sido that was merged (전남 / 광주 2026-06, now
 * 전남광주통합특별시 2026-12) would add boundaries with old codes over the new ones.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ingest.auto-collect.enabled", havingValue = "true")
public class EmdBoundaryService {

	/** SHP inside a zip: LSMD_ADM_SECT_UMD_{sido}_{yyyyMM}.shp */
	private static final Pattern SHP_NAME = Pattern.compile("LSMD_ADM_SECT_UMD_(\\d{2})_(\\d{6})\\.shp");

	/** Encoding of the DBF when the zip has no .cpg. */
	private static final Charset DEFAULT_CHARSET = Charset.forName("EUC-KR");

	private final EmdBoundaryRepository repository;

	/** Plain string: Spring would read a Path value as a resource location. */
	@Value("${ingest.boundary-dir}")
	private String boundaryDirSetting;

	/**
	 * Turns on PostGIS, makes emd_boundary, and loads the zips when the table is empty.
	 *
	 * @return boundaries in the table
	 * @throws IllegalStateException when the table is empty and the folder has no zip to load
	 */
	@Transactional
	public long prepare() {
		repository.createTable();
		long count = repository.count();
		if (count > 0) {
			return count;
		}
		long loaded = load();
		log.info("Boundary load finished: {} boundaries from {}", loaded, boundaryDir().toAbsolutePath());
		return loaded;
	}

	/** @return true when emd_boundary is missing or has no row, so the next transform loads it */
	@Transactional(readOnly = true)
	public boolean isEmpty() {
		return !repository.exists() || repository.count() == 0;
	}

	/** Reads every zip of the newest month into emd_boundary. */
	private long load() {
		Map<String, List<Path>> zipsByMonth = zipsByMonth();
		if (zipsByMonth.isEmpty()) {
			throw new IllegalStateException("No boundary zip (LSMD_ADM_SECT_UMD_*.zip) in "
				+ boundaryDir().toAbsolutePath() + ". Download them from "
				+ "https://www.vworld.kr/dtmk/dtmk_ntads_s002.do?svcCde=MK&dsId=30603");
		}
		String month = ((TreeMap<String, List<Path>>)zipsByMonth).lastKey();
		zipsByMonth.forEach((otherMonth, zips) -> {
			if (!otherMonth.equals(month)) {
				log.info("Boundary zips skipped (older than {}): {}", month, zips);
			}
		});
		long loaded = 0;
		for (Path zip : zipsByMonth.get(month)) {
			List<EmdBoundaryRow> rows = readZip(zip);
			int inserted = repository.insert(rows);
			log.info("Boundary zip loaded: {} rows={} inserted={}", zip.getFileName(), rows.size(), inserted);
			loaded += inserted;
		}
		return loaded;
	}

	/** Month (yyyyMM, from the SHP name inside) -> zips, oldest month first. */
	private Map<String, List<Path>> zipsByMonth() {
		Map<String, List<Path>> result = new TreeMap<>();
		if (!Files.isDirectory(boundaryDir())) {
			return result;
		}
		try (Stream<Path> files = Files.list(boundaryDir())) {
			for (Path zip : files.filter(f -> f.getFileName().toString().endsWith(".zip")).sorted().toList()) {
				String month = shpMonth(zip);
				if (month != null) {
					result.computeIfAbsent(month, key -> new ArrayList<>()).add(zip);
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot list " + boundaryDir(), e);
		}
		return result;
	}

	/** @return yyyyMM of the SHP in the zip, null when the zip has none */
	private String shpMonth(Path zip) {
		try (ZipFile zipFile = new ZipFile(zip.toFile())) {
			return zipFile.stream()
				.map(entry -> SHP_NAME.matcher(fileName(entry)))
				.filter(Matcher::matches)
				.map(matcher -> matcher.group(2))
				.findFirst()
				.orElse(null);
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot open " + zip, e);
		}
	}

	/** Unzips into a temporary folder and reads EMD_CD, EMD_NM and the polygon of each feature. */
	private List<EmdBoundaryRow> readZip(Path zip) {
		Path dir = null;
		try {
			dir = Files.createTempDirectory("emd-boundary-");
			Path shp = null;
			Charset charset = DEFAULT_CHARSET;
			try (ZipFile zipFile = new ZipFile(zip.toFile())) {
				for (ZipEntry entry : zipFile.stream().toList()) {
					String name = fileName(entry);
					if (entry.isDirectory() || name.isEmpty()) {
						continue;
					}
					Path target = dir.resolve(name);
					try (InputStream in = zipFile.getInputStream(entry)) {
						Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
					}
					if (SHP_NAME.matcher(name).matches()) {
						shp = target;
					} else if (name.endsWith(".cpg")) {
						charset = Charset.forName(Files.readString(target).trim());
					}
				}
			}
			if (shp == null) {
				throw new IllegalStateException("No LSMD_ADM_SECT_UMD SHP in " + zip);
			}
			return readShp(shp, charset);
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read " + zip, e);
		} finally {
			deleteQuietly(dir);
		}
	}

	private List<EmdBoundaryRow> readShp(Path shp, Charset charset) throws IOException {
		List<EmdBoundaryRow> rows = new ArrayList<>();
		WKBWriter wkbWriter = new WKBWriter();
		ShapefileDataStore store = new ShapefileDataStore(shp.toUri().toURL());
		try {
			store.setCharset(charset);
			try (SimpleFeatureIterator features = store.getFeatureSource().getFeatures().features()) {
				while (features.hasNext()) {
					SimpleFeature feature = features.next();
					String code = String.valueOf(feature.getAttribute("EMD_CD")).trim();
					String name = String.valueOf(feature.getAttribute("EMD_NM")).trim();
					Geometry geometry = (Geometry)feature.getDefaultGeometry();
					if (geometry != null && !geometry.isEmpty()) {
						rows.add(new EmdBoundaryRow(code, name, wkbWriter.write(geometry)));
					}
				}
			}
		} finally {
			store.dispose();
		}
		return rows;
	}

	/** Name of the entry without any folder, so nothing is written outside the temporary folder. */
	private static String fileName(ZipEntry entry) {
		Path name = Path.of(entry.getName()).getFileName();
		return name == null ? "" : name.toString();
	}

	private static void deleteQuietly(Path dir) {
		if (dir == null) {
			return;
		}
		try (Stream<Path> files = Files.walk(dir)) {
			files.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
		} catch (IOException e) {
			log.warn("Cannot delete {}", dir, e);
		}
	}

	private Path boundaryDir() {
		return Path.of(boundaryDirSetting);
	}
}
