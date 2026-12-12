package com.traveltogether.ingest.tourapi.service;

import com.traveltogether.ingest.tourapi.client.TourApiClient;
import com.traveltogether.ingest.tourapi.config.TourApiProperties;
import com.traveltogether.ingest.tourapi.dto.TourApiPage;
import com.traveltogether.ingest.tourapi.repository.TourApiPlaceRepository;
import com.traveltogether.ingest.common.CollectResult;
import com.traveltogether.ingest.common.FullCollectResult;
import com.traveltogether.ingest.progress.CollectProgress;
import com.traveltogether.ingest.progress.CollectProgressRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects areaBasedList2 into tour_api_place.
 * collectTest: page 1 of each content type. collectAll: every page, resuming from collect_progress.
 */
@Service
public class TourApiCollectService {

    private static final Logger log = LoggerFactory.getLogger(TourApiCollectService.class);
    private static final String SOURCE = "TOUR_API";

    private final TourApiProperties properties;
    private final TourApiClient client;
    private final TourApiPlaceRepository repository;
    private final CollectProgressRepository progressRepository;
    private final TransactionTemplate transactionTemplate;

    public TourApiCollectService(TourApiProperties properties, TourApiClient client, TourApiPlaceRepository repository,
                                 CollectProgressRepository progressRepository, TransactionTemplate transactionTemplate) {
        this.properties = properties;
        this.client = client;
        this.repository = repository;
        this.progressRepository = progressRepository;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Every page of every content type. Resumes from collect_progress and skips DONE types.
     * Stops the whole run on the first error (e.g. daily limit) or when max-calls-per-run is reached.
     *
     * @param restart true to start every type again from page 1
     */
    public List<FullCollectResult> collectAll(boolean restart) {
        int rows = properties.numOfRows();
        int maxCalls = properties.maxCallsPerRun();
        int calls = 0;
        boolean stopped = false;
        List<FullCollectResult> results = new ArrayList<>();

        for (String contentTypeId : properties.contentTypeIds()) {
            CollectProgress progress = progressRepository.findOrCreate(SOURCE, contentTypeId);
            if (restart) {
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
                    progressRepository.markError(SOURCE, contentTypeId, e.getMessage());
                    progress = progressRepository.findOrCreate(SOURCE, contentTypeId);
                    stopped = true;
                    error = e.getMessage();
                    break;
                }

                int totalPages = (int) ((page.totalCount() + rows - 1) / rows);
                int nextPage = pageNo + 1;
                String status = nextPage > totalPages ? CollectProgress.DONE : CollectProgress.IN_PROGRESS;
                // Save the places and the progress together, so they never disagree.
                Integer saved = transactionTemplate.execute(tx -> {
                    int n = repository.upsertAll(page.items());
                    progressRepository.savePage(SOURCE, contentTypeId, nextPage, page.totalCount(), totalPages, status);
                    return n;
                });
                typeSaved += saved == null ? 0 : saved;
                progress = progressRepository.findOrCreate(SOURCE, contentTypeId);
            }

            results.add(new FullCollectResult(contentTypeId, progress.totalCount(), progress.totalPages(),
                    progress.nextPage(), progress.status(), typeCalls, typeSaved, error));
        }
        log.info("TourAPI full collect finished: calls={} stopped={}", calls, stopped);
        return results;
    }

    public List<CollectResult> collectTest() {
        List<CollectResult> results = new ArrayList<>();
        for (String contentTypeId : properties.contentTypeIds()) {
            try {
                TourApiPage page = client.areaBasedList(contentTypeId, 1, properties.numOfRows());
                int saved = repository.upsertAll(page.items());
                results.add(CollectResult.success(contentTypeId, page.totalCount(), page.items().size(), saved));
            } catch (RuntimeException e) {
                log.warn("TourAPI collect failed: contentTypeId={}", contentTypeId, e);
                results.add(CollectResult.failure(contentTypeId, e.getMessage()));
            }
        }
        return results;
    }
}
