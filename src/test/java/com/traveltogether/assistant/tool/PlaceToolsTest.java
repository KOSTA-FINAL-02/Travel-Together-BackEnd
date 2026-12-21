package com.traveltogether.assistant.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import com.traveltogether.course.dto.response.GetCoursePlaceInfoResponseDto;
import com.traveltogether.course.dto.response.GetCoursePlaceResponseDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.place.dto.response.GetReviewResponseDto;
import com.traveltogether.place.dto.response.GetReviewResponseDto.ReviewChipSummary;
import com.traveltogether.place.dto.response.GetTripPlacesResponseDto;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.place.service.ReviewService;
import com.traveltogether.trip.dto.response.GetTripDetailResponseDto;
import com.traveltogether.trip.service.TripService;

class PlaceToolsTest {

	/** 태그는 많이 선택된 순서로 세고, 리뷰 본문은 최근 3개를 100자까지만 담는다 */
	@Test
	void searchPlacesTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		ReviewService reviewService = mock(ReviewService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "서울", null, null, List.of()));
		when(placeService.getTripPlaces(any(), any(), any(), any(), any(), any())).thenReturn(List.of(
			new GetTripPlacesResponseDto(11L, 1L, 1L, "빵집", "서울", null, null, "주소", null, null, null, null, null,
				false)));
		ReviewChipSummary quiet = new ReviewChipSummary(1L, "QUIET", "조용해요");
		ReviewChipSummary tasty = new ReviewChipSummary(2L, "TASTY", "맛있어요");
		when(reviewService.getReviews(11L)).thenReturn(List.of(
			review("가".repeat(150), quiet, tasty), review("둘", tasty), review("셋"), review("넷")));

		PlaceTools.PlaceSummary place = new PlaceTools(placeService, tripService, reviewService, mock(CourseService.class))
			.searchPlaces("빵", null, null, new ToolContext(Map.of(
				AssistantToolContext.MEMBER_ID, 7L, AssistantToolContext.TRIP_ID, 3L)))
			.places()
			.getFirst();

		assertThat(place.reviewCount()).isEqualTo(4);
		assertThat(place.reviewChips()).containsExactly(Map.entry("맛있어요", 2L), Map.entry("조용해요", 1L));
		assertThat(place.recentReviews()).containsExactly("가".repeat(100), "둘", "셋");
	}

	/** 지역이 없는 여행은 전국을 검색하지 않고 이유를 돌려준다 */
	@Test
	void searchPlacesWithoutRegionTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, null, null, null, null, List.of()));

		PlaceTools.SearchResult result = new PlaceTools(placeService, tripService, mock(ReviewService.class), mock(CourseService.class))
			.searchPlaces("빵", null, null, new ToolContext(Map.of(
				AssistantToolContext.MEMBER_ID, 7L, AssistantToolContext.TRIP_ID, 3L)));

		assertThat(result.notice()).contains("지역");
		assertThat(result.places()).isEmpty();
		verifyNoInteractions(placeService);
	}

	/** 기준 장소를 주면 가까운 순 검색을 쓴다 */
	@Test
	void searchNearbyPlacesTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "서울", null, null, List.of()));

		new PlaceTools(placeService, tripService, mock(ReviewService.class), mock(CourseService.class))
			.searchPlaces(null, null, 11L, new ToolContext(Map.of(
				AssistantToolContext.MEMBER_ID, 7L, AssistantToolContext.TRIP_ID, 3L)));

		verify(placeService).getNearbyTripPlaces(7L, 3L, 1L, null, null, 11L, 15);
	}

	/** 이름마다 후보를 돌려주고, 한 글자 이름은 찾지 않는다 */
	@Test
	void findPlacesByNamesTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "전주", null, null, List.of()));
		when(placeService.getTripPlacesByName(7L, 3L, 1L, null, "경기전", 3)).thenReturn(List.of(
			new GetTripPlacesResponseDto(11L, 1L, 1L, "경기전", "전주", null, null, "주소", null, null, null, null, null,
				false)));

		PlaceTools.MatchResult result = new PlaceTools(placeService, tripService, mock(ReviewService.class), mock(CourseService.class))
			.findPlacesByNames(List.of(new PlaceTools.NameQuery("경기전", null), new PlaceTools.NameQuery("절", null)),
				new ToolContext(Map.of(AssistantToolContext.MEMBER_ID, 7L, AssistantToolContext.TRIP_ID, 3L)));

		assertThat(result.matches()).extracting(PlaceTools.NameMatch::name).containsExactly("경기전");
		assertThat(result.matches().getFirst().candidates()).extracting(PlaceTools.Candidate::placeId)
			.containsExactly(11L);
	}

	/** 코스에 담긴 곳을 빼고 찾고, 거리가 비슷하면 북마크한 곳이 먼저, 그 밖에는 가까운 순이다 */
	@Test
	void recommendNearCourseTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		CourseService courseService = mock(CourseService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "전주", null, null, List.of()));
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(
			course(1, coursePlace(100L, "경기전", "127.000000", "35.000000")),
			course(2, coursePlace(200L, "덕진공원", "127.100000", "35.000000"))));
		when(placeService.getTripPlacesNearPoints(any(), any(), any(), any(), any(), any(), any(), anyInt()))
			.thenReturn(List.of(
				candidate(1L, "먼 빵집", "127.000000", "35.004000", true),
				candidate(2L, "가까운 빵집", "127.000000", "35.000100", false),
				candidate(3L, "북마크 빵집", "127.000000", "35.000500", true)));

		PlaceTools.RecommendResult result = new PlaceTools(placeService, tripService, mock(ReviewService.class),
			courseService).recommendNearCourse(List.of("빵"), null, 1, context());

		assertThat(result.places()).extracting(PlaceTools.Recommendation::placeName)
			.containsExactly("북마크 빵집", "가까운 빵집", "먼 빵집");
		assertThat(shown.get()).isEqualTo(result.places());
		assertThat(result.places().getFirst().nearPlaceName()).isEqualTo("경기전");
		assertThat(result.places().getFirst().distanceMeters()).isBetween(50, 60);
		// 1일차만 기준으로 삼되, 다른 일차에 담긴 곳도 추천에서 뺀다
		verify(placeService).getTripPlacesNearPoints(7L, 3L, 1L, null, List.of("빵"),
			List.of(new PlaceService.Point(new BigDecimal("127.000000"), new BigDecimal("35.000000"))),
			List.of(100L, 200L), 15);
	}

	/** 코스에 장소가 없으면 검색하지 않고 이유를 돌려준다 */
	@Test
	void recommendNearEmptyCourseTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		CourseService courseService = mock(CourseService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "전주", null, null, List.of()));
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(course(1)));

		PlaceTools.RecommendResult result = new PlaceTools(placeService, tripService, mock(ReviewService.class),
			courseService).recommendNearCourse(List.of("빵"), null, null, context());

		assertThat(result.notice()).contains("코스");
		verifyNoInteractions(placeService);
	}

	private final AtomicReference<List<PlaceTools.Recommendation>> shown = new AtomicReference<>();

	private ToolContext context() {
		return new ToolContext(Map.of(AssistantToolContext.MEMBER_ID, 7L, AssistantToolContext.TRIP_ID, 3L,
			AssistantToolContext.RECOMMENDATIONS, shown));
	}

	private GetCourseResponseDto course(int day, GetCoursePlaceResponseDto... places) {
		return new GetCourseResponseDto((long)day, day, null, 0L, List.of(places));
	}

	private GetCoursePlaceResponseDto coursePlace(long placeId, String name, String x, String y) {
		return new GetCoursePlaceResponseDto(placeId, CourseSection.LUNCH, 1, null,
			new GetCoursePlaceInfoResponseDto(placeId, name, "TOUR", null, new BigDecimal(x), new BigDecimal(y), null));
	}

	private GetTripPlacesResponseDto candidate(long placeId, String name, String x, String y, boolean bookmarked) {
		return new GetTripPlacesResponseDto(placeId, 1L, 1L, name, "전주", new BigDecimal(x), new BigDecimal(y), "주소",
			null, null, null, null, null, bookmarked);
	}

	private GetReviewResponseDto review(String content, ReviewChipSummary... chips) {
		return new GetReviewResponseDto(1L, 1L, "닉네임", content, null, null, List.of(chips));
	}
}
