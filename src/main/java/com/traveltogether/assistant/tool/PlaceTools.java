package com.traveltogether.assistant.tool;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.traveltogether.place.dto.response.GetReviewResponseDto;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.place.service.ReviewService;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;

/** 장소를 찾는 도구 */
@Component
@RequiredArgsConstructor
public class PlaceTools {

	private static final int SEARCH_SIZE = 10;
	/** 모델에 보내는 장소당 리뷰 본문 수와 길이. 리뷰가 많아져도 요청 크기가 계속 늘지 않게 자른다 */
	private static final int REVIEW_SIZE = 3;
	private static final int REVIEW_LENGTH = 100;

	private static final String NO_REGION = "여행 지역이 아직 정해지지 않아 장소를 검색하지 않았습니다. 방장이 여행 지역을 설정해야 합니다.";

	private final PlaceService placeService;
	private final TripService tripService;
	private final ReviewService reviewService;

	@Tool(description = "현재 여행 지역에서 이름에 검색어가 들어간 장소를 최대 10개 찾는다. 장소마다 리뷰 수, 많이 선택된 리뷰 태그, 최근 리뷰를 함께 준다")
	public SearchResult searchPlaces(
		@ToolParam(description = "장소 이름에 들어갈 짧은 검색어. 예: 빵, 박물관") String keyword,
		ToolContext context) {

		Long memberId = AssistantToolContext.memberId(context);
		Long tripId = AssistantToolContext.tripId(context);
		Long regionId = tripService.getTripDetail(memberId, tripId).regionId();
		// 지역 없이 조회하면 지역 조건이 빠져 전국 장소가 나온다
		if (regionId == null) {
			return new SearchResult(NO_REGION, List.of());
		}

		List<PlaceSummary> places = placeService
			.getTripPlaces(memberId, tripId, regionId, null, keyword, PageRequest.of(0, SEARCH_SIZE))
			.stream()
			.map(place -> {
				List<GetReviewResponseDto> reviews = reviewService.getReviews(place.placeId());
				return new PlaceSummary(place.placeId(), place.placeName(), place.address(), place.x(),
					place.y(), place.isBookmarked(), reviews.size(), countChips(reviews), recentContents(reviews));
			})
			.toList();
		return new SearchResult(null, places);
	}

	/** 태그(칩) 이름별 선택 횟수. 많은 순서 */
	private Map<String, Long> countChips(List<GetReviewResponseDto> reviews) {
		return reviews.stream()
			.flatMap(review -> review.reviewChips().stream())
			.collect(Collectors.groupingBy(GetReviewResponseDto.ReviewChipSummary::label, Collectors.counting()))
			.entrySet().stream()
			.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
			.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, Long::sum, LinkedHashMap::new));
	}

	/** 최근 리뷰 본문. 작성자 정보는 모델에 보내지 않는다 */
	private List<String> recentContents(List<GetReviewResponseDto> reviews) {
		return reviews.stream()
			.limit(REVIEW_SIZE)
			.map(GetReviewResponseDto::content)
			.map(content -> content.length() > REVIEW_LENGTH ? content.substring(0, REVIEW_LENGTH) : content)
			.toList();
	}

	/** notice는 검색하지 못한 이유. 검색했으면 null */
	public record SearchResult(String notice, List<PlaceSummary> places) {
	}

	public record PlaceSummary(Long placeId, String placeName, String address, BigDecimal x, BigDecimal y,
		boolean bookmarked, int reviewCount, Map<String, Long> reviewChips, List<String> recentReviews) {
	}
}
