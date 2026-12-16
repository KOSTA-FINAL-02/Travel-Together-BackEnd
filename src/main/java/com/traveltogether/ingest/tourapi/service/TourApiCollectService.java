package com.traveltogether.ingest.tourapi.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.traveltogether.ingest.common.CollectAllResponse;
import com.traveltogether.ingest.common.CollectLock;
import com.traveltogether.ingest.common.CollectTestResponse;
import com.traveltogether.ingest.progress.CollectProgress;
import com.traveltogether.ingest.progress.CollectProgressRepository;
import com.traveltogether.ingest.tourapi.client.TourApiClient;
import com.traveltogether.ingest.tourapi.config.TourApiProperties;
import com.traveltogether.ingest.tourapi.dto.TourApiPage;
import com.traveltogether.ingest.tourapi.repository.TourApiPlaceRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Collects areaBasedList2 into tour_api_place.
 * collectTest: page 1 of each content type. collectAll: every page, resuming from collect_progress.
 * Each page is saved in its own transaction (TransactionTemplate), so a stopped run resumes from the next page.
 * Both collects hold the TOUR_API lock, so they never run at the same time.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TourApiCollectService {

	public static final String SOURCE = "TOUR_API";

	private final TourApiProperties properties;
	private final TourApiClient client;
	private final TourApiPlaceRepository repository;
	private final CollectProgressRepository progressRepository;
	private final TransactionTemplate transactionTemplate;
	private final CollectLock collectLock;

	/**
	 * Every page of every content type. Resumes from collect_progress and skips DONE types.
	 * An API error (e.g. daily limit) or reaching max-calls-per-run stops the whole run.
	 * A save error marks only that type as ERROR and moves on to the next type.
	 *
	 * @param restart true to start every type again from page 1. Types not reached because the run stopped
	 *                keep their progress.
	 */
	public List<CollectAllResponse> collectAll(boolean restart) {
		return collectLock.run(SOURCE, () -> collectAllPages(restart));
	}

	private List<CollectAllResponse> collectAllPages(boolean restart) {
		int rows = properties.numOfRows();
		int maxCalls = properties.maxCallsPerRun();
		int calls = 0;
		boolean stopped = false;
		List<CollectAllResponse> results = new ArrayList<>();

		for (String contentTypeId : properties.contentTypeIds()) {
			CollectProgress progress = progressRepository.findOrCreate(SOURCE, contentTypeId);
			if (restart && !stopped) {
				progressRepository.reset(SOURCE, contentTypeId);
				progress = progressRepository.findOrCreate(SOURCE, contentTypeId);
			}
			int typeCalls = 0;
			int typeSaved = 0;
			String error = null;

			while (!stopped && !progress.isDone()) {
				if (calls >= maxCalls) {
					stopped = true;
					error = "Stopped: reached max-calls-per-run (" + maxCalls + ")";
					break;
				}
				int pageNo = progress.nextPage();
				TourApiPage page;
				calls++;
				typeCalls++;
				try {
					page = client.areaBasedList(contentTypeId, pageNo, rows);
				} catch (RuntimeException e) {
					log.warn("TourAPI full collect failed: contentTypeId={} pageNo={}", contentTypeId, pageNo, e);
					markError(contentTypeId, e.getMessage());
					progress = progressRepository.findOrCreate(SOURCE, contentTypeId);
					stopped = true;
					error = e.getMessage();
					break;
				}

				int totalPages = (int) ((page.totalCount() + rows - 1) / rows);
				int nextPage = pageNo + 1;
				String status = nextPage > totalPages ? CollectProgress.DONE : CollectProgress.IN_PROGRESS;
				try {
					// Save the places and the progress together, so they never disagree.
					Integer saved = transactionTemplate.execute(tx -> {
						int n = repository.upsertAll(page.items());
						progressRepository.savePage(SOURCE, contentTypeId, nextPage, page.totalCount(), totalPages,
							status);
						return n;
					});
					typeSaved += saved == null ? 0 : saved;
				} catch (RuntimeException e) {
					log.warn("TourAPI save failed: contentTypeId={} pageNo={}", contentTypeId, pageNo, e);
					markError(contentTypeId, e.getMessage());
					progress = progressRepository.findOrCreate(SOURCE, contentTypeId);
					error = e.getMessage();
					break;
				}
				progress = progressRepository.findOrCreate(SOURCE, contentTypeId);
			}

			results.add(new CollectAllResponse(contentTypeId, progress.totalCount(), progress.totalPages(),
				progress.nextPage(), progress.status(), typeCalls, typeSaved, error));
		}
		log.info("TourAPI full collect finished: calls={} stopped={}", calls, stopped);
		return results;
	}

	/** Records an error; a failure here (e.g. the DB is down) is only logged so the run can go on. */
	private void markError(String contentTypeId, String message) {
		try {
			progressRepository.markError(SOURCE, contentTypeId, message);
		} catch (RuntimeException e) {
			log.warn("TourAPI markError failed: contentTypeId={}", contentTypeId, e);
		}
	}

	public List<CollectTestResponse> collectTest() {
		return collectLock.run(SOURCE, this::collectFirstPages);
	}

	private List<CollectTestResponse> collectFirstPages() {
		List<CollectTestResponse> results = new ArrayList<>();
		for (String contentTypeId : properties.contentTypeIds()) {
			try {
				TourApiPage page = client.areaBasedList(contentTypeId, 1, properties.numOfRows());
				int saved = repository.upsertAll(page.items());
				results.add(CollectTestResponse.success(contentTypeId, page.totalCount(), page.items().size(), saved));
			} catch (RuntimeException e) {
				log.warn("TourAPI collect failed: contentTypeId={}", contentTypeId, e);
				results.add(CollectTestResponse.failure(contentTypeId, e.getMessage()));
			}
		}
		return results;
	}
}
