package com.traveltogether.ingest.common;

import com.traveltogether.ingest.progress.CollectProgress;
import com.traveltogether.ingest.tourapi.service.TourApiCollectService;
import com.traveltogether.ingest.vworld.service.VworldCollectService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * Runs the full collect of every source on each start of the server, resuming from collect_progress.
 * The first start collects everything. On a restart or redeploy (the DB survives them), DONE codes are
 * skipped without any API call, and unfinished codes (IN_PROGRESS / ERROR / never reached) continue from
 * the page where they stopped. When every code is DONE, no API is called.
 * Runs in a background thread after startup, so the server serves requests meanwhile.
 * Turn off with ingest.auto-collect.enabled=false.
 */
@Component
@ConditionalOnProperty(name = "ingest.auto-collect.enabled", havingValue = "true", matchIfMissing = true)
public class AutoCollectRunner {

    private static final Logger log = LoggerFactory.getLogger(AutoCollectRunner.class);

    private final TourApiCollectService tourApiCollectService;
    private final VworldCollectService vworldCollectService;

    public AutoCollectRunner(TourApiCollectService tourApiCollectService, VworldCollectService vworldCollectService) {
        this.tourApiCollectService = tourApiCollectService;
        this.vworldCollectService = vworldCollectService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void collectOnStart() {
        Thread.ofVirtual().name("auto-collect").start(() -> {
            run(TourApiCollectService.SOURCE, () -> tourApiCollectService.collectAll(false));
            run(VworldCollectService.SOURCE, () -> vworldCollectService.collectAll(false));
        });
    }

    /** One source; a failure is logged and does not stop the next source. */
    private void run(String source, Supplier<List<FullCollectResult>> collect) {
        try {
            List<FullCollectResult> results = collect.get();
            int calls = results.stream().mapToInt(FullCollectResult::calls).sum();
            long notDone = results.stream().filter(r -> !CollectProgress.DONE.equals(r.status())).count();
            if (calls == 0 && notDone == 0) {
                log.info("Auto collect: nothing to collect, every code is DONE (source={})", source);
            } else {
                log.info("Auto collect finished: source={} calls={} codes={} notDone={}",
                        source, calls, results.size(), notDone);
            }
        } catch (RuntimeException e) {
            log.warn("Auto collect failed: source={}", source, e);
        }
    }
}
