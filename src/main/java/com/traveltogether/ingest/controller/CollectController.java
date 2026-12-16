package com.traveltogether.ingest.controller;

import com.traveltogether.ingest.common.CollectResult;
import com.traveltogether.ingest.common.FullCollectResult;
import com.traveltogether.ingest.tourapi.service.TourApiCollectService;
import com.traveltogether.ingest.vworld.dto.CountCheckResult;
import com.traveltogether.ingest.vworld.dto.PageCheckResult;
import com.traveltogether.ingest.vworld.service.VworldCollectService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Collect endpoints. Local use only for now; restrict to admins before deploying.
 */
@RestController
@RequestMapping("/admin/collect")
public class CollectController {

    private final TourApiCollectService tourApiCollectService;
    private final VworldCollectService vworldCollectService;

    public CollectController(TourApiCollectService tourApiCollectService, VworldCollectService vworldCollectService) {
        this.tourApiCollectService = tourApiCollectService;
        this.vworldCollectService = vworldCollectService;
    }

    /**
     * Every page of every content type, resuming where the last run stopped.
     * Waits until the run finishes. restart=true starts again from page 1.
     */
    @PostMapping("/tour-api")
    public List<FullCollectResult> collectTourApi(@RequestParam(defaultValue = "false") boolean restart) {
        return tourApiCollectService.collectAll(restart);
    }

    /** One call per content type (7 calls). */
    @PostMapping("/tour-api/test")
    public List<CollectResult> collectTourApiTest() {
        return tourApiCollectService.collectTest();
    }

    /**
     * Every page of every category code marked 저장 in the classification CSV, resuming where the last run stopped.
     * Waits until the run finishes. restart=true starts again from page 1.
     */
    @PostMapping("/vworld")
    public List<FullCollectResult> collectVworld(@RequestParam(defaultValue = "false") boolean restart) {
        return vworldCollectService.collectAll(restart);
    }

    /** One call per category code (7 calls). */
    @PostMapping("/vworld/test")
    public List<CollectResult> collectVworldTest() {
        return vworldCollectService.collectTest();
    }

    /**
     * Requests the given pages of one category code without saving, to check whether later pages are served.
     * Example: ?category=020309001050&pages=1,2,100,165
     */
    @PostMapping("/vworld/page-check")
    public List<PageCheckResult> checkVworldPages(@RequestParam String category, @RequestParam List<Integer> pages) {
        return vworldCollectService.checkPages(category, pages);
    }

    /** Item count of every category code marked 저장 (345 calls with size=1). Nothing is saved. */
    @PostMapping("/vworld/count-check")
    public CountCheckResult checkVworldCounts() {
        return vworldCollectService.checkCounts();
    }
}
