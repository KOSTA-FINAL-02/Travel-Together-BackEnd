package com.traveltogether.ingest.common;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.ingest.progress.CollectProgress;
import com.traveltogether.ingest.tourapi.service.TourApiCollectService;
import com.traveltogether.ingest.vworld.service.VworldCollectService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Runs the full collect of every source on each start of the server, resuming from collect_progress.
 * The first start collects everything. On a restart or redeploy (the DB survives them), DONE codes are
 * skipped without any API call, and unfinished codes (IN_PROGRESS / ERROR / never reached) continue from
 * the page where they stopped. When every code is DONE, no API is called.
 * Runs in a background thread after startup, so the server serves requests meanwhile.
 * If a manual collect of the same source is already running, that source is skipped.
 * Off by default. Turn on with INGEST_AUTO_COLLECT_ENABLED=true in .env (ingest.auto-collect.enabled).
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ingest.auto-collect.enabled", havingValue = "true")
public class AutoCollectRunner {

	private final TourApiCollectService tourApiCollectService;
	private final VworldCollectService vworldCollectService;

	@EventListener(ApplicationReadyEvent.class)
	public void collectOnStart() {
		Thread.ofVirtual().name("auto-collect").start(() -> {
			run(TourApiCollectService.SOURCE, () -> tourApiCollectService.collectAll(false));
			run(VworldCollectService.SOURCE, () -> vworldCollectService.collectAll(false));
		});
	}

	/** One source; a failure is logged and does not stop the next source. */
	private void run(String source, Supplier<List<CollectAllResponse>> collect) {
		try {
			List<CollectAllResponse> results = collect.get();
			int calls = results.stream().mapToInt(CollectAllResponse::calls).sum();
			long notDone = results.stream().filter(r -> !CollectProgress.DONE.equals(r.status())).count();
			if (calls == 0 && notDone == 0) {
				log.info("Auto collect: nothing to collect, every code is DONE (source={})", source);
			} else {
				log.info("Auto collect finished: source={} calls={} codes={} notDone={}",
					source, calls, results.size(), notDone);
			}
		} catch (CustomException e) {
			if (e.getErrorCode() == ErrorCode.COLLECT_ALREADY_RUNNING) {
				log.info("Auto collect skipped: a collect of source={} is already running", source);
			} else {
				log.warn("Auto collect failed: source={}", source, e);
			}
		} catch (RuntimeException e) {
			log.warn("Auto collect failed: source={}", source, e);
		}
	}
}
