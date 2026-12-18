package com.traveltogether.ingest.vworld.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.traveltogether.ingest.common.CollectAllResponse;
import com.traveltogether.ingest.common.CollectLock;
import com.traveltogether.ingest.common.CollectTestResponse;
import com.traveltogether.ingest.progress.CollectProgress;
import com.traveltogether.ingest.progress.CollectProgressRepository;
import com.traveltogether.ingest.vworld.client.VworldClient;
import com.traveltogether.ingest.vworld.config.VworldProperties;
import com.traveltogether.ingest.vworld.dto.CheckCountResponse;
import com.traveltogether.ingest.vworld.dto.CheckPageResponse;
import com.traveltogether.ingest.vworld.dto.VworldItem;
import com.traveltogether.ingest.vworld.dto.VworldPage;
import com.traveltogether.ingest.vworld.repository.VworldPlaceRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Collects VWorld places into vworld_place.
 * collectTest: page 1 of each configured category code.
 * collectAll: every page of every code marked 저장 in the classification CSV, resuming from collect_progress.
 * Each page is saved in its own transaction (TransactionTemplate), so a stopped run resumes from the next page.
 * Both collects hold the VWORLD lock, so they never run at the same time.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VworldCollectService {

	public static final String SOURCE = "VWORLD";
	/** Copy of data/브이월드/장소분류코드_분류결과.csv */
	private static final String CATEGORY_CSV = "vworld/장소분류코드_분류결과.csv";
	private static final String SAVE_STATUS = "저장";

	private final VworldProperties properties;
	private final VworldClient client;
	private final VworldPlaceRepository repository;
	private final CollectProgressRepository progressRepository;
	private final TransactionTemplate transactionTemplate;
	private final CollectLock collectLock;

	/**
	 * Every page of every code marked 저장. Resumes from collect_progress and skips DONE codes.
	 * An API or save error marks only that code as ERROR and moves on to the next code; the next run resumes it
	 * from the failed page. The whole run stops when max-calls-per-run is reached.
	 *
	 * @param restart true to start every code again from page 1. Codes not reached because the run stopped
	 *                keep their progress.
	 */
	public List<CollectAllResponse> collectAll(boolean restart) {
		return collectLock.run(SOURCE, () -> collectAllPages(restart));
	}

	private List<CollectAllResponse> collectAllPages(boolean restart) {
		int size = properties.size();
		int maxCalls = properties.maxCallsPerRun();
		int calls = 0;
		boolean stopped = false;
		List<CollectAllResponse> results = new ArrayList<>();

		for (String[] row : readSaveRows()) {
			String code = row[0];
			CollectProgress progress = progressRepository.findOrCreate(SOURCE, code);
			if (restart && !stopped) {
				progressRepository.reset(SOURCE, code);
				progress = progressRepository.findOrCreate(SOURCE, code);
			}
			int codeCalls = 0;
			int codeSaved = 0;
			String error = null;

			while (!stopped && !progress.isDone()) {
				if (calls >= maxCalls) {
					stopped = true;
					error = "Stopped: reached max-calls-per-run (" + maxCalls + ")";
					break;
				}
				int pageNo = progress.nextPage();
				VworldPage page;
				calls++;
				codeCalls++;
				try {
					page = client.searchPlaces(code, pageNo, size);
				} catch (RuntimeException e) {
					log.warn("VWorld full collect failed: category={} page={}", code, pageNo, e);
					markError(code, e.getMessage());
					progress = progressRepository.findOrCreate(SOURCE, code);
					error = e.getMessage();
					break;
				}

				int totalPages = (int) ((page.totalCount() + size - 1) / size);
				int nextPage = pageNo + 1;
				String status = nextPage > totalPages ? CollectProgress.DONE : CollectProgress.IN_PROGRESS;
				try {
					// Save the places and the progress together, so they never disagree.
					Integer saved = transactionTemplate.execute(tx -> {
						int n = repository.upsertAll(page.items(), code);
						progressRepository.savePage(SOURCE, code, nextPage, page.totalCount(), totalPages, status);
						return n;
					});
					codeSaved += saved == null ? 0 : saved;
				} catch (RuntimeException e) {
					log.warn("VWorld save failed: category={} page={}", code, pageNo, e);
					markError(code, e.getMessage());
					progress = progressRepository.findOrCreate(SOURCE, code);
					error = e.getMessage();
					break;
				}
				progress = progressRepository.findOrCreate(SOURCE, code);
			}

			results.add(new CollectAllResponse(code, progress.totalCount(), progress.totalPages(),
				progress.nextPage(), progress.status(), codeCalls, codeSaved, error));
		}
		log.info("VWorld full collect finished: calls={} stopped={}", calls, stopped);
		return results;
	}

	/** Records an error; a failure here (e.g. the DB is down) is only logged so the run can go on. */
	private void markError(String code, String message) {
		try {
			progressRepository.markError(SOURCE, code, message);
		} catch (RuntimeException e) {
			log.warn("VWorld markError failed: category={}", code, e);
		}
	}

	public List<CollectTestResponse> collectTest() {
		return collectLock.run(SOURCE, this::collectFirstPages);
	}

	private List<CollectTestResponse> collectFirstPages() {
		List<CollectTestResponse> results = new ArrayList<>();
		for (String categoryCode : properties.categoryCodes()) {
			try {
				VworldPage page = client.searchPlaces(categoryCode, 1, properties.size());
				int saved = repository.upsertAll(page.items(), categoryCode);
				results.add(CollectTestResponse.success(categoryCode, page.totalCount(), page.items().size(), saved));
			} catch (RuntimeException e) {
				log.warn("VWorld collect failed: category={}", categoryCode, e);
				results.add(CollectTestResponse.failure(categoryCode, e.getMessage()));
			}
		}
		return results;
	}

	/**
	 * Requests the given pages of one category code with the max size, without saving.
	 * Checks whether later pages are served. A failed page does not stop the others.
	 */
	public List<CheckPageResponse> checkPages(String categoryCode, List<Integer> pages) {
		List<CheckPageResponse> results = new ArrayList<>();
		for (int pageNo : pages) {
			try {
				VworldPage page = client.searchPlaces(categoryCode, pageNo, properties.size());
				List<VworldItem> items = page.items();
				String firstId = items.isEmpty() ? null : items.getFirst().id();
				String lastId = items.isEmpty() ? null : items.getLast().id();
				results.add(new CheckPageResponse(pageNo, page.totalCount(), items.size(), firstId, lastId, null));
			} catch (RuntimeException e) {
				log.warn("VWorld page check failed: category={} page={}", categoryCode, pageNo, e);
				results.add(new CheckPageResponse(pageNo, 0, 0, null, null, e.getMessage()));
			}
		}
		return results;
	}

	/**
	 * Requests every code marked 저장 in the classification CSV once with size=1, to get its total count.
	 * Nothing is saved. A failed code does not stop the others.
	 */
	public CheckCountResponse checkCounts() {
		List<CheckCountResponse.CodeCount> codes = new ArrayList<>();
		Map<String, long[]> sums = new LinkedHashMap<>(); // app category -> {code count, item count}
		long total = 0;

		for (String[] row : readSaveRows()) {
			String code = row[0];
			String detail = row[4];
			String appCategory = row[6];
			long count = 0;
			String error = null;
			try {
				count = client.searchPlaces(code, 1, 1).totalCount();
			} catch (RuntimeException e) {
				log.warn("VWorld count check failed: category={}", code, e);
				error = e.getMessage();
			}
			codes.add(new CheckCountResponse.CodeCount(code, detail, appCategory, count, error));
			long[] sum = sums.computeIfAbsent(appCategory, k -> new long[2]);
			sum[0]++;
			sum[1] += count;
			total += count;
		}

		Map<String, CheckCountResponse.CategorySum> byAppCategory = new LinkedHashMap<>();
		sums.forEach((k, v) -> byAppCategory.put(k, new CheckCountResponse.CategorySum((int) v[0], v[1])));
		log.info("VWorld count check finished: codes={} total={}", codes.size(), total);
		return new CheckCountResponse(codes, byAppCategory, total);
	}

	/**
	 * Rows of the classification CSV whose 상태 is 저장. Also used by the place transform.
	 * Columns: code,대분류,중분류,소분류,세분류,상태,앱카테고리,그룹,확인
	 */
	public List<String[]> readSaveRows() {
		List<String[]> rows = new ArrayList<>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
				new ClassPathResource(CATEGORY_CSV).getInputStream(), StandardCharsets.UTF_8))) {
			reader.readLine(); // header
			String line;
			while ((line = reader.readLine()) != null) {
				String[] row = splitCsvLine(line);
				if (row.length >= 7 && SAVE_STATUS.equals(row[5])) {
					rows.add(row);
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read " + CATEGORY_CSV, e);
		}
		return rows;
	}

	/** Splits one CSV line, keeping commas inside double quotes ("" is an escaped quote). */
	private static String[] splitCsvLine(String line) {
		List<String> fields = new ArrayList<>();
		StringBuilder field = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < line.length(); i++) {
			char c = line.charAt(i);
			if (quoted) {
				if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
					field.append('"');
					i++;
				} else if (c == '"') {
					quoted = false;
				} else {
					field.append(c);
				}
			} else if (c == '"') {
				quoted = true;
			} else if (c == ',') {
				fields.add(field.toString());
				field.setLength(0);
			} else {
				field.append(c);
			}
		}
		fields.add(field.toString());
		return fields.toArray(String[]::new);
	}
}
