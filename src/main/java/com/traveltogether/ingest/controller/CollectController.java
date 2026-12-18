package com.traveltogether.ingest.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.ingest.common.CollectAllResponse;
import com.traveltogether.ingest.common.CollectTestResponse;
import com.traveltogether.ingest.tourapi.service.TourApiCollectService;
import com.traveltogether.ingest.transform.PlaceTransformResponse;
import com.traveltogether.ingest.transform.PlaceTransformService;
import com.traveltogether.ingest.vworld.dto.CheckCountResponse;
import com.traveltogether.ingest.vworld.dto.CheckPageResponse;
import com.traveltogether.ingest.vworld.service.VworldCollectService;

import lombok.RequiredArgsConstructor;

/**
 * Collect endpoints. Local use only for now; restrict to admins before deploying.
 * A collect of the same source that is already running is rejected with COLLECT_ALREADY_RUNNING (409).
 */
@RestController
@RequestMapping("/api/v1/admin/collections")
@RequiredArgsConstructor
public class CollectController {

	private final TourApiCollectService tourApiCollectService;
	private final VworldCollectService vworldCollectService;
	private final PlaceTransformService placeTransformService;

	/**
	 * Every page of every content type, resuming where the last run stopped.
	 * Waits until the run finishes. restart=true starts again from page 1.
	 */
	@PostMapping("/tour-api")
	public ResponseEntity<BaseResponseDto<List<CollectAllResponse>>> collectTourApi(
		@RequestParam(defaultValue = "false") boolean restart) {
		return BaseResponseDto.ok(tourApiCollectService.collectAll(restart));
	}

	/** One call per content type (7 calls). */
	@PostMapping("/tour-api/test")
	public ResponseEntity<BaseResponseDto<List<CollectTestResponse>>> collectTourApiTest() {
		return BaseResponseDto.ok(tourApiCollectService.collectTest());
	}

	/**
	 * Every page of every category code marked 저장 in the classification CSV, resuming where the last run stopped.
	 * Waits until the run finishes. restart=true starts again from page 1.
	 */
	@PostMapping("/vworld")
	public ResponseEntity<BaseResponseDto<List<CollectAllResponse>>> collectVworld(
		@RequestParam(defaultValue = "false") boolean restart) {
		return BaseResponseDto.ok(vworldCollectService.collectAll(restart));
	}

	/** One call per category code (7 calls). */
	@PostMapping("/vworld/test")
	public ResponseEntity<BaseResponseDto<List<CollectTestResponse>>> collectVworldTest() {
		return BaseResponseDto.ok(vworldCollectService.collectTest());
	}

	/**
	 * Requests the given pages of one category code without saving, to check whether later pages are served.
	 * Example: ?category=020309001050&pages=1,2,100,165
	 */
	@PostMapping("/vworld/page-check")
	public ResponseEntity<BaseResponseDto<List<CheckPageResponse>>> checkVworldPages(
		@RequestParam String category,
		@RequestParam List<Integer> pages) {
		return BaseResponseDto.ok(vworldCollectService.checkPages(category, pages));
	}

	/**
	 * Transforms tour_api_place and vworld_place into place (upsert by source and source_id).
	 * Waits until the run finishes. Calls no external API.
	 */
	@PostMapping("/place-transform")
	public ResponseEntity<BaseResponseDto<PlaceTransformResponse>> transformPlaces() {
		return BaseResponseDto.ok(placeTransformService.transform());
	}

	/** Item count of every category code marked 저장 (345 calls with size=1). Nothing is saved. */
	@PostMapping("/vworld/count-check")
	public ResponseEntity<BaseResponseDto<CheckCountResponse>> checkVworldCounts() {
		return BaseResponseDto.ok(vworldCollectService.checkCounts());
	}
}
