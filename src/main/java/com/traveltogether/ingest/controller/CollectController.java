package com.traveltogether.ingest.controller;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.ingest.common.CollectAllResponse;
import com.traveltogether.ingest.tourapi.service.TourApiCollectService;
import com.traveltogether.ingest.transform.PlaceTransformResponse;
import com.traveltogether.ingest.transform.PlaceTransformService;
import com.traveltogether.ingest.vworld.service.VworldCollectService;

import lombok.RequiredArgsConstructor;

/**
 * Collect endpoints. Exists only on the machine with ingest.auto-collect.enabled=true (404 elsewhere).
 * A collect of the same source that is already running is rejected with COLLECT_ALREADY_RUNNING (409).
 */
@RestController
@RequestMapping("/api/v1/admin/collections")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ingest.auto-collect.enabled", havingValue = "true")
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

	/**
	 * Every page of every category code marked 저장 in the classification CSV, resuming where the last run stopped.
	 * Waits until the run finishes. restart=true starts again from page 1.
	 */
	@PostMapping("/vworld")
	public ResponseEntity<BaseResponseDto<List<CollectAllResponse>>> collectVworld(
		@RequestParam(defaultValue = "false") boolean restart) {
		return BaseResponseDto.ok(vworldCollectService.collectAll(restart));
	}

	/**
	 * Transforms tour_api_place and vworld_place into place (upsert by source and source_id).
	 * Waits until the run finishes. Calls only the VWorld address API, for places whose coordinates and address
	 * disagree (cached in geocode_cache).
	 */
	@PostMapping("/place-transform")
	public ResponseEntity<BaseResponseDto<PlaceTransformResponse>> transformPlaces() {
		return BaseResponseDto.ok(placeTransformService.transform());
	}
}
