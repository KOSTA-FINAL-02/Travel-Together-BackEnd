package com.traveltogether.assistant.tool;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;

/** 장소를 찾는 도구 */
@Component
@RequiredArgsConstructor
public class PlaceTools {

	private static final int SEARCH_SIZE = 10;

	private final PlaceService placeService;
	private final TripService tripService;

	@Tool(description = "현재 여행 지역에서 이름에 검색어가 들어간 장소를 최대 10개 찾는다")
	public List<PlaceSummary> searchPlaces(
		@ToolParam(description = "장소 이름에 들어갈 짧은 검색어. 예: 빵, 박물관") String keyword,
		ToolContext context) {

		Long memberId = AssistantToolContext.memberId(context);
		Long tripId = AssistantToolContext.tripId(context);
		Long regionId = tripService.getTripDetail(memberId, tripId).regionId();

		return placeService
			.getTripPlaces(memberId, tripId, regionId, null, keyword, PageRequest.of(0, SEARCH_SIZE))
			.stream()
			.map(place -> new PlaceSummary(place.placeId(), place.placeName(), place.address(), place.x(),
				place.y(), place.isBookmarked()))
			.toList();
	}

	public record PlaceSummary(Long placeId, String placeName, String address, BigDecimal x, BigDecimal y,
		boolean bookmarked) {
	}
}
