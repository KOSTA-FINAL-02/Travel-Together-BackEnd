package com.traveltogether.assistant.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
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
import com.traveltogether.place.dto.response.GetBookmarksResponseDto;
import com.traveltogether.place.dto.response.GetReviewResponseDto;
import com.traveltogether.place.dto.response.GetReviewResponseDto.ReviewChipSummary;
import com.traveltogether.place.dto.response.GetTripPlacesResponseDto;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.service.BookmarkService;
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

		PlaceTools.PlaceSummary place = new PlaceTools(placeService, tripService, reviewService,
			mock(CourseService.class), mock(BookmarkService.class))
			.searchPlaces("빵", null, null, new ToolContext(Map.of(
				AssistantToolContext.MEMBER_ID, 7L, AssistantToolContext.TRIP_ID, 3L)))
			.places()
			.getFirst();

		assertThat(place.reviewCount()).isEqualTo(4);
		assertThat(place.reviewChips()).containsExactly(Map.entry("맛있어요", 2L), Map.entry("조용해요", 1L));
		assertThat(place.recentReviews()).containsExactly("가".repeat(100), "둘", "셋");
	}

	/** 실내 추천은 두 출처에 따로 있는 같은 장소를 사진이 있는 쪽 하나로 합치고, 실외 말이 섞인 이름은 뺀다 */
	@Test
	void recommendIndoorTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		CourseService courseService = mock(CourseService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "제주", null, null, List.of()));
		GetCourseResponseDto course = new GetCourseResponseDto(1L, 1, null, 0L, List.of(
			new GetCoursePlaceResponseDto(1L, CourseSection.MORNING, 1, null, new GetCoursePlaceInfoResponseDto(10L,
				"화순해수욕장", "TOUR", null, new BigDecimal("126.33"), new BigDecimal("33.24"), null))));
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(course));
		when(placeService.getCategoryId(CategoryCode.TOUR)).thenReturn(1L);
		when(placeService.getCategoryId(CategoryCode.LEISURE)).thenReturn(2L);
		when(placeService.getTripPlacesNearPoints(any(), any(), any(), eq(1L), any(),
			any(), any(), anyInt())).thenReturn(List.of(
				indoorPlace(11L, "제주유리박물관", "33.250", null),
				indoorPlace(12L, "유리 박물관(제주)", "33.251", "photo.jpg"),
				indoorPlace(13L, "바다공원 전시관", "33.250", null)));

		List<PlaceTools.Recommendation> places = new PlaceTools(placeService, tripService, mock(ReviewService.class),
			courseService, mock(BookmarkService.class)).recommendIndoor(7L, 3L, course).places();

		assertThat(places).extracting(PlaceTools.Recommendation::placeId).containsExactly(12L);
	}

	/** 이름이 모두 괄호 안에 있으면 비교할 이름이 없으므로, 가까이 있어도 다른 장소로 본다 */
	@Test
	void recommendIndoorWithBlankNameTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		CourseService courseService = mock(CourseService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "제주", null, null, List.of()));
		GetCourseResponseDto course = new GetCourseResponseDto(1L, 1, null, 0L,
			List.of(registeredPlace(10L, "화순해수욕장", "TOUR", "33.240")));
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(course));
		when(placeService.getCategoryId(CategoryCode.TOUR)).thenReturn(1L);
		when(placeService.getCategoryId(CategoryCode.LEISURE)).thenReturn(2L);
		when(placeService.getTripPlacesNearPoints(any(), any(), any(), eq(1L), any(),
			any(), any(), anyInt())).thenReturn(List.of(
				indoorPlace(11L, "(박물관)", "33.250", "photo.jpg"),
				indoorPlace(12L, "유리박물관", "33.250", null)));

		List<PlaceTools.Recommendation> places = new PlaceTools(placeService, tripService, mock(ReviewService.class),
			courseService, mock(BookmarkService.class)).recommendIndoor(7L, 3L, course).places();

		assertThat(places).extracting(PlaceTools.Recommendation::placeId).containsExactlyInAnyOrder(11L, 12L);
	}

	/** 코스에 담긴 실내 장소는 다른 ID로 저장된 것도 빼고, 이름만 겹치는 카페·관광지 때문에 실내 장소를 빼지는 않는다 */
	@Test
	void recommendIndoorWithoutRegisteredPlaceTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		CourseService courseService = mock(CourseService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "제주", null, null, List.of()));
		GetCourseResponseDto outdoorCourse = new GetCourseResponseDto(1L, 1, null, 0L,
			List.of(registeredPlace(10L, "화순해수욕장", "TOUR", "33.240")));
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(outdoorCourse,
			new GetCourseResponseDto(2L, 2, null, 0L, List.of(
				registeredPlace(20L, "해양박물관", "TOUR", "33.250"),
				registeredPlace(21L, "유리박물관 카페", "CAFE", "33.260"),
				registeredPlace(22L, "의림지", "TOUR", "33.270")))));
		when(placeService.getCategoryId(CategoryCode.TOUR)).thenReturn(1L);
		when(placeService.getCategoryId(CategoryCode.LEISURE)).thenReturn(2L);
		when(placeService.getTripPlacesNearPoints(any(), any(), any(), eq(1L), any(),
			any(), any(), anyInt())).thenReturn(List.of(
				indoorPlace(11L, "해양박물관(제주)", "33.250", "photo.jpg"),
				indoorPlace(12L, "유리박물관", "33.260", null),
				indoorPlace(13L, "의림지 역사박물관", "33.270", null),
				indoorPlace(14L, "해양박물관", "33.300", null)));

		List<PlaceTools.Recommendation> places = new PlaceTools(placeService, tripService, mock(ReviewService.class),
			courseService, mock(BookmarkService.class)).recommendIndoor(7L, 3L, outdoorCourse).places();

		assertThat(places).extracting(PlaceTools.Recommendation::placeId).containsExactly(12L, 13L, 14L);
	}

	private GetCoursePlaceResponseDto registeredPlace(Long id, String name, String category, String y) {
		return new GetCoursePlaceResponseDto(id, CourseSection.MORNING, 1, null, new GetCoursePlaceInfoResponseDto(id,
			name, category, null, new BigDecimal("126.33"), new BigDecimal(y), null));
	}

	private GetTripPlacesResponseDto indoorPlace(Long id, String name, String y, String thumbnailUrl) {
		return new GetTripPlacesResponseDto(id, 1L, 1L, name, "제주", new BigDecimal("126.33"), new BigDecimal(y),
			"주소", null, null, thumbnailUrl, null, null, false);
	}

	/** 지역이 없는 여행은 전국을 검색하지 않고 이유를 돌려준다 */
	@Test
	void searchPlacesWithoutRegionTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, null, null, null, null, List.of()));

		PlaceTools.SearchResult result = new PlaceTools(placeService, tripService, mock(ReviewService.class),
			mock(CourseService.class), mock(BookmarkService.class))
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

		new PlaceTools(placeService, tripService, mock(ReviewService.class), mock(CourseService.class),
			mock(BookmarkService.class))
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

		PlaceTools.MatchResult result = new PlaceTools(placeService, tripService, mock(ReviewService.class),
			mock(CourseService.class), mock(BookmarkService.class))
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
			courseService, mock(BookmarkService.class)).recommendNearCourse(List.of("빵"), null, 1, context());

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
			courseService, mock(BookmarkService.class)).recommendNearCourse(List.of("빵"), null, null, context());

		assertThat(result.notice()).contains("코스");
		verifyNoInteractions(placeService);
	}

	/** 코스에 담긴 숙소는 일정에 넣을 수 있게 주고, 후보 숙소와 여행 지역 밖의 북마크는 이름만 따로 준다 */
	@Test
	void getBookmarksTest() {
		PlaceService placeService = mock(PlaceService.class);
		TripService tripService = mock(TripService.class);
		CourseService courseService = mock(CourseService.class);
		BookmarkService bookmarkService = mock(BookmarkService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, 1L, "전주", null, null, List.of()));
		when(placeService.getCategoryId(CategoryCode.LODGING)).thenReturn(10L);
		when(placeService.getCategoryId(CategoryCode.FOOD)).thenReturn(20L);
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(
			course(1), course(2, coursePlace(12L, "담은 숙소", "127.000000", "35.000000"))));
		when(bookmarkService.getBookmarks(7L, 3L)).thenReturn(List.of(
			bookmark(11L, "식당", 20L, 1L), bookmark(12L, "담은 숙소", 10L, 1L), bookmark(13L, "후보 숙소", 10L, 1L),
			bookmark(14L, "다른 지역 식당", 20L, 2L), bookmark(15L, "지역 없는 식당", 20L, null)));

		PlaceTools.BookmarkResult result = new PlaceTools(placeService, tripService, mock(ReviewService.class),
			courseService, bookmarkService).getBookmarks(context());

		assertThat(result.notice()).isNull();
		assertThat(result.places()).extracting(PlaceTools.BookmarkedPlace::placeId).containsExactly(11L, 12L);
		assertThat(result.places()).extracting(PlaceTools.BookmarkedPlace::category)
			.containsExactly(CategoryCode.FOOD, CategoryCode.LODGING);
		assertThat(result.places()).extracting(PlaceTools.BookmarkedPlace::courseDay).containsExactly(null, 2);
		assertThat(result.lodgingCandidates()).containsExactly("후보 숙소");
		assertThat(result.outsideRegion()).containsExactly("다른 지역 식당", "지역 없는 식당");
	}

	/** 지역이 없는 여행은 일정을 만들 수 없으므로 북마크를 조회하지 않고 이유를 돌려준다 */
	@Test
	void getBookmarksWithoutRegionTest() {
		TripService tripService = mock(TripService.class);
		BookmarkService bookmarkService = mock(BookmarkService.class);
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 2, null, null, null, null, null, null, List.of()));

		PlaceTools.BookmarkResult result = new PlaceTools(mock(PlaceService.class), tripService,
			mock(ReviewService.class), mock(CourseService.class), bookmarkService).getBookmarks(context());

		assertThat(result.notice()).contains("지역");
		assertThat(result.places()).isEmpty();
		verifyNoInteractions(bookmarkService);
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

	private GetBookmarksResponseDto bookmark(Long placeId, String name, Long categoryId, Long regionId) {
		return new GetBookmarksResponseDto(placeId, placeId, categoryId, regionId, null, name, null, null, "주소", null,
			null, null, null, null);
	}

	private GetReviewResponseDto review(String content, ReviewChipSummary... chips) {
		return new GetReviewResponseDto(1L, 1L, "닉네임", content, null, null, List.of(chips));
	}
}
