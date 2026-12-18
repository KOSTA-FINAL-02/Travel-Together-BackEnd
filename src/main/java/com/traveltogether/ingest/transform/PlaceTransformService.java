package com.traveltogether.ingest.transform;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.ingest.boundary.EmdBoundaryService;
import com.traveltogether.ingest.common.CollectLock;
import com.traveltogether.ingest.vworld.client.VworldClient;
import com.traveltogether.ingest.vworld.service.VworldCollectService;
import com.traveltogether.place.enums.CategoryCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Transforms the collect tables (tour_api_place, vworld_place) into place.
 * VWorld category comes from the classification CSV: the code we requested (query_category) -> 앱카테고리.
 * 교통 has no CategoryCode and is skipped, and so are the groups in EXCLUDED_GROUPS.
 * Region: the legal eup/myeon/dong boundary that holds the coordinates (emd_boundary, PostGIS). Places whose
 * address sigungu disagrees, or that have no region, are looked up by address (VWorld address API) and fixed;
 * places still without a region are deleted when they have no address (an address keeps them, region_id NULL).
 * Every place that needs a look goes to a CSV in ingest.report-dir.
 * Holds the PLACE_TRANSFORM lock, so two runs never overlap.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ingest.auto-collect.enabled", havingValue = "true")
public class PlaceTransformService {

	public static final String LOCK_KEY = "PLACE_TRANSFORM";

	/** Legal-dong codes and names in use (MOLIT, 2026-09-29). */
	private static final String LEGAL_DONG_CSV = "region/legal_dong_code.csv";

	/** 앱카테고리 of the classification CSV -> category. 교통 is left out on purpose. */
	private static final Map<String, CategoryCode> CATEGORY_BY_APP_CATEGORY = Map.of(
		"관광지", CategoryCode.TOUR,
		"음식점", CategoryCode.FOOD,
		"카페", CategoryCode.CAFE,
		"레저", CategoryCode.LEISURE,
		"쇼핑", CategoryCode.SHOP,
		"숙소", CategoryCode.LODGING);

	/** 그룹 of the classification CSV that are not travel places. */
	private static final Set<String> EXCLUDED_GROUPS = Set.of("편의점·슈퍼마켓", "노래방·PC방·카지노");

	/** A point outside every boundary takes the nearest boundary within this distance. */
	private static final int NEAR_BOUNDARY_METERS = 1000;

	/** Report file name. Each run overwrites it, so only the latest result is kept. */
	private static final String REPORT_FILE = "place_region_issue.csv";

	private final PlaceTransformRepository repository;
	private final EmdBoundaryService emdBoundaryService;
	private final VworldCollectService vworldCollectService;
	private final VworldClient vworldClient;
	private final CollectLock collectLock;

	/** Plain string: Spring would read a Path value as a resource location. */
	@Value("${ingest.report-dir}")
	private String reportDirSetting;

	/**
	 * Loads the boundaries if needed, upserts TourAPI first, then VWorld (which skips places TourAPI already has),
	 * sets region_id of every place from its coordinates, fixes the places that need it by address, writes them to
	 * a CSV, and deletes the places left with no address and no region.
	 */
	@Transactional
	public PlaceTransformResponse transform() {
		return collectLock.run(LOCK_KEY, () -> {
			long boundaries = emdBoundaryService.prepare();
			int tourApi = repository.upsertTourApi();
			Map<String, CategoryCode> categoryByCode = vworldCategoryByCode();
			int vworld = repository.upsertVworld(categoryByCode);
			repository.loadLegalDongs(readLegalDongs());
			repository.matchRegions(NEAR_BOUNDARY_METERS);
			Map<String, Long> methods = repository.countRegionMethods();
			repository.markReasons();
			int geocodeCalls = geocodeTargets();
			repository.fixRegions(NEAR_BOUNDARY_METERS);
			Map<String, Long> fixes = repository.countFixes();
			Path report = writeIssueReport();
			int regionChanged = repository.applyRegions();
			int moved = repository.applyCoordinates();
			int deleted = repository.deleteNoRegion();
			long[] regionCounts = repository.countRegions();
			long regionMatched = regionCounts[0];
			long regionUnmatched = regionCounts[1] - regionCounts[0];
			log.info("Place transform finished: boundaries={} tourApi={} vworld={} vworldCodes={} regionChanged={} "
				+ "moved={} deleted={} regionMatched={} regionUnmatched={}",
				boundaries, tourApi, vworld, categoryByCode.size(), regionChanged, moved, deleted, regionMatched,
				regionUnmatched);
			log.info("Region match: {} fixes: {} geocodeCalls={} report={}", methods, fixes, geocodeCalls,
				report.toAbsolutePath());
			if (regionUnmatched > 0) {
				log.warn("{} places kept without a region (they have an address, or another table points at them); "
					+ "see {}", regionUnmatched, report.toAbsolutePath());
			}
			return new PlaceTransformResponse(tourApi, vworld, categoryByCode.size(), regionMatched, regionUnmatched,
				deleted, report.toAbsolutePath().toString());
		});
	}

	/**
	 * Looks up, in the VWorld address API, the addresses of MISMATCH / NO_REGION places that are not in
	 * geocode_cache yet (parcel first, then road), and stores every answer, found or not, so the next run calls
	 * nothing for them. A failed call is logged and the address is tried again next run.
	 *
	 * @return API calls made
	 */
	private int geocodeTargets() {
		int calls = 0;
		for (String address : repository.findGeocodeTargets()) {
			try {
				String type = "PARCEL";
				calls++;
				double[] coord = vworldClient.getCoord(address, type);
				if (coord == null) {
					type = "ROAD";
					calls++;
					coord = vworldClient.getCoord(address, type);
				}
				repository.saveGeocode(address, coord == null ? null : type, coord);
			} catch (RuntimeException e) {
				log.warn("Geocode failed, tried again next run: {}", address, e);
			}
		}
		return calls;
	}

	/** @return true when place is empty or the boundaries are not loaded yet, so a transform must run */
	@Transactional(readOnly = true)
	public boolean isTransformNeeded() {
		return repository.countRegions()[1] == 0 || emdBoundaryService.isEmpty();
	}

	/**
	 * Writes the places that need a look (NEAR_BOUNDARY, NO_REGION, MISMATCH, with the fix) to
	 * {report-dir}/place_region_issue.csv (overwritten every run), UTF-8 with BOM so Excel shows Korean.
	 */
	private Path writeIssueReport() {
		Path file = reportDir().resolve(REPORT_FILE);
		try {
			Files.createDirectories(reportDir());
			try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
				writer.write('\uFEFF');
				writeCsvLine(writer, PlaceTransformRepository.ISSUE_COLUMNS);
				int rows = repository.writeIssues(values -> writeCsvLine(writer, values));
				log.info("Region issue report: {} rows", rows);
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot write " + file, e);
		}
		return file;
	}

	private static void writeCsvLine(BufferedWriter writer, List<String> values) {
		StringBuilder line = new StringBuilder();
		for (int i = 0; i < values.size(); i++) {
			if (i > 0) {
				line.append(',');
			}
			String value = values.get(i);
			if (value != null) {
				line.append('"').append(value.replace("\"", "\"\"")).append('"');
			}
		}
		try {
			writer.write(line.toString());
			writer.newLine();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Rows of the legal-dong CSV as {code, name}. Columns: code,name */
	private List<String[]> readLegalDongs() {
		List<String[]> rows = new ArrayList<>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
				new ClassPathResource(LEGAL_DONG_CSV).getInputStream(), StandardCharsets.UTF_8))) {
			reader.readLine(); // header
			String line;
			while ((line = reader.readLine()) != null) {
				if (!line.isBlank()) {
					rows.add(line.split(",", 2));
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read " + LEGAL_DONG_CSV, e);
		}
		return rows;
	}

	/** VWorld category code -> category, from the CSV rows marked 저장. */
	private Map<String, CategoryCode> vworldCategoryByCode() {
		Map<String, CategoryCode> result = new LinkedHashMap<>();
		for (String[] row : vworldCollectService.readSaveRows()) {
			String code = row[0];
			CategoryCode category = CATEGORY_BY_APP_CATEGORY.get(row[6]);
			String group = row.length > 7 ? row[7] : "";
			if (category != null && !EXCLUDED_GROUPS.contains(group)) {
				result.put(code, category);
			}
		}
		return result;
	}

	private Path reportDir() {
		return Path.of(reportDirSetting);
	}
}
