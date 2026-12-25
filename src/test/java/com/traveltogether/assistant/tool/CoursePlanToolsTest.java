package com.traveltogether.assistant.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import com.traveltogether.assistant.dto.response.CoursePlanResponseDto;
import com.traveltogether.course.dto.response.GetCoursePlaceInfoResponseDto;
import com.traveltogether.course.dto.response.GetCoursePlaceResponseDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.place.dto.response.GetBookmarksResponseDto;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.entity.Region;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.dto.response.GetTripDetailResponseDto;
import com.traveltogether.trip.service.TripService;

class CoursePlanToolsTest {

	private final TripService tripService = mock(TripService.class);
	private final CourseService courseService = mock(CourseService.class);
	private final PlaceService placeService = mock(PlaceService.class);
	private final BookmarkService bookmarkService = mock(BookmarkService.class);
	private final AtomicReference<CoursePlanResponseDto> plan = new AtomicReference<>();
	private final ToolContext context = new ToolContext(Map.of(AssistantToolContext.MEMBER_ID, 7L,
		AssistantToolContext.TRIP_ID, 3L, AssistantToolContext.COURSE_PLAN, plan));

	/** 구간 순서로 정렬해 일차의 course_id와 함께 담는다 */
	@Test
	void proposeCourseTest() {
		givenTrip();
		givenPlace(11L, 1L);
		givenPlace(12L, 1L);

		CoursePlanTools.ProposeResult result = tools().proposeCourse(List.of(new CoursePlanTools.DayPlan(1, List.of(
			new CoursePlanTools.PlanPlace(12L, CourseSection.DINNER, "저녁"),
			new CoursePlanTools.PlanPlace(11L, CourseSection.MORNING, "아침")))), null, null, context);

		assertThat(result.shown()).isTrue();
		CoursePlanResponseDto.Day day = plan.get().days().getFirst();
		assertThat(day.courseId()).isEqualTo(100L);
		assertThat(day.places()).extracting(CoursePlanResponseDto.Place::placeId).containsExactly(11L, 12L);
	}

	/** 다른 지역 장소나 없는 일차는 보여 주지 않는다 */
	@Test
	void proposeCourseRejectTest() {
		givenTrip();
		givenPlace(11L, 2L);
		CoursePlanTools.PlanPlace place = new CoursePlanTools.PlanPlace(11L, CourseSection.LUNCH, "점심");

		assertThat(tools().proposeCourse(List.of(new CoursePlanTools.DayPlan(1, List.of(place))), null, null, context)
			.shown()).isFalse();
		assertThat(tools().proposeCourse(List.of(new CoursePlanTools.DayPlan(9, List.of(place))), null, null, context)
			.shown()).isFalse();
		assertThat(plan.get()).isNull();
	}

	/** 일차 정보가 없는 여행은 다시 시도하지 않게 이유를 알려 준다 */
	@Test
	void proposeCourseWithoutCoursesTest() {
		givenTrip();
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of());

		CoursePlanTools.ProposeResult result = tools().proposeCourse(List.of(new CoursePlanTools.DayPlan(1,
			List.of(new CoursePlanTools.PlanPlace(11L, CourseSection.LUNCH, "점심")))), null, null, context);

		assertThat(result.shown()).isFalse();
		assertThat(result.message()).contains("일차 정보가 없어", "다시 부르지 마세요");
	}

	/** 여행 일차가 빠지면 거절하고, 사용자가 일부 일차만 원했으면 받는다 */
	@Test
	void proposeCourseMissingDayTest() {
		givenTrip();
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(
			new GetCourseResponseDto(100L, 1, null, 0L, List.of()),
			new GetCourseResponseDto(101L, 2, null, 0L, List.of())));
		givenPlace(11L, 1L);
		List<CoursePlanTools.DayPlan> firstDayOnly = List.of(new CoursePlanTools.DayPlan(1,
			List.of(new CoursePlanTools.PlanPlace(11L, CourseSection.LUNCH, "점심"))));

		CoursePlanTools.ProposeResult rejected = tools().proposeCourse(firstDayOnly, null, null, context);

		assertThat(rejected.shown()).isFalse();
		assertThat(rejected.message()).contains("2일차");
		assertThat(tools().proposeCourse(firstDayOnly, true, null, context).shown()).isTrue();
	}

	/** 같은 장소를 두 번 넣으면 거절하고, 저장해 둔 카드를 다시 만들 때는 받는다 */
	@Test
	void proposeCourseRepeatedPlaceTest() {
		givenTrip();
		givenPlace(11L, 1L);
		List<CoursePlanTools.DayPlan> repeated = List.of(new CoursePlanTools.DayPlan(1, List.of(
			new CoursePlanTools.PlanPlace(11L, CourseSection.LUNCH, "점심"),
			new CoursePlanTools.PlanPlace(11L, CourseSection.DINNER, "저녁"))));

		CoursePlanTools.ProposeResult rejected = tools().proposeCourse(repeated, null, null, context);

		assertThat(rejected.shown()).isFalse();
		assertThat(rejected.message()).contains("두 번");
		assertThat(tools().restoreCoursePlan(7L, 3L, repeated)).isNotNull();
	}

	/** 북마크만으로 짤 때 북마크하지 않은 장소는 거절하고, 저장해 둔 카드는 북마크를 지운 뒤에도 다시 만든다 */
	@Test
	void proposeOnlyBookmarksTest() {
		givenTrip();
		givenPlace(11L, 1L);
		givenPlace(12L, 1L);
		when(bookmarkService.getBookmarks(7L, 3L)).thenReturn(List.of(bookmark(11L, 3L, 1L)));
		List<CoursePlanTools.DayPlan> mixed = List.of(new CoursePlanTools.DayPlan(1, List.of(
			new CoursePlanTools.PlanPlace(11L, CourseSection.MORNING, "북마크"),
			new CoursePlanTools.PlanPlace(12L, CourseSection.LUNCH, "검색한 곳"))));

		CoursePlanTools.ProposeResult rejected = tools().proposeCourse(mixed, null, true, context);

		assertThat(rejected.shown()).isFalse();
		assertThat(rejected.message()).contains("12", "북마크 일정에 넣을 수 없습니다");
		assertThat(plan.get()).isNull();
		assertThat(tools().proposeCourse(mixed, null, null, context).shown()).isTrue();
		assertThat(tools().restoreCoursePlan(7L, 3L, mixed)).isNotNull();
	}

	/** 북마크한 숙소는 코스에 담아 확정한 곳만 받는다. 담지 않은 숙소는 후보라 거절한다 */
	@Test
	void proposeOnlyBookmarksLodgingTest() {
		givenTrip();
		GetCoursePlaceResponseDto lodging = coursePlace(13L, CourseSection.DINNER, "LODGING", 0);
		when(placeService.getCategoryId(CategoryCode.LODGING)).thenReturn(1L);
		when(bookmarkService.getBookmarks(7L, 3L)).thenReturn(List.of(bookmark(13L, 1L, 1L)));
		List<CoursePlanTools.DayPlan> days = List.of(new CoursePlanTools.DayPlan(1,
			List.of(new CoursePlanTools.PlanPlace(13L, CourseSection.DINNER, "숙소"))));

		CoursePlanTools.ProposeResult rejected = tools().proposeCourse(days, null, true, context);
		assertThat(rejected.shown()).isFalse();
		assertThat(rejected.message()).contains("13", "북마크 일정에 넣을 수 없습니다");
		assertThat(plan.get()).isNull();

		givenCourses(course(1, lodging));
		assertThat(tools().proposeCourse(days, null, true, context).shown()).isTrue();
	}

	/** 북마크만으로 짤 때 빈 일차는 넣을 수 있는 북마크를 다 쓴 뒤에만 받는다. 숙소와 다른 지역 북마크는 남아도 된다 */
	@Test
	void proposeOnlyBookmarksMissingDayTest() {
		givenTrip();
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(
			new GetCourseResponseDto(100L, 1, null, 0L, List.of()),
			new GetCourseResponseDto(101L, 2, null, 0L, List.of())));
		givenPlace(11L, 1L);
		when(placeService.getCategoryId(CategoryCode.LODGING)).thenReturn(1L);
		GetBookmarksResponseDto used = bookmark(11L, 3L, 1L);
		GetBookmarksResponseDto lodging = bookmark(13L, 1L, 1L);
		GetBookmarksResponseDto outside = bookmark(14L, 3L, 2L);
		List<CoursePlanTools.DayPlan> firstDayOnly = List.of(new CoursePlanTools.DayPlan(1,
			List.of(new CoursePlanTools.PlanPlace(11L, CourseSection.LUNCH, "점심"))));

		when(bookmarkService.getBookmarks(7L, 3L)).thenReturn(List.of(used, lodging, outside, bookmark(12L, 3L, 1L)));
		CoursePlanTools.ProposeResult rejected = tools().proposeCourse(firstDayOnly, null, true, context);
		assertThat(rejected.shown()).isFalse();
		assertThat(rejected.message()).contains("2일차", "1곳");
		assertThat(tools().proposeCourse(firstDayOnly, true, true, context).shown()).isTrue();

		when(bookmarkService.getBookmarks(7L, 3L)).thenReturn(List.of(used, lodging, outside));
		assertThat(tools().proposeCourse(firstDayOnly, null, true, context).shown()).isTrue();
	}

	/** 식당은 제자리에 두고 나머지를 오전과 오후에 걸쳐 짧은 순서로 놓는다. 저장해 둔 일정으로 같은 카드를 다시 만든다 */
	@Test
	void proposeRouteTest() {
		givenTrip();
		givenCourses(course(1, coursePlace(11L, CourseSection.DINNER, "TOUR", 0),
			coursePlace(12L, CourseSection.DINNER, "TOUR", 3), coursePlace(13L, CourseSection.DINNER, "FOOD", 1),
			coursePlace(14L, CourseSection.DINNER, "TOUR", 2)));

		CoursePlanTools.RouteResult result = tools().proposeRoute(List.of(new CoursePlanTools.RouteDay(1, List.of(
			new CoursePlanTools.RoutePlace(12L, CourseSection.MORNING),
			new CoursePlanTools.RoutePlace(13L, CourseSection.LUNCH),
			new CoursePlanTools.RoutePlace(14L, CourseSection.LUNCH),
			new CoursePlanTools.RoutePlace(11L, CourseSection.LUNCH)))), context);

		assertThat(result.shown()).isTrue();
		assertThat(result.message()).contains("약 5.3km에서 약 2.6km", "새 일정으로 교체", "지출이 연결되지 않았으면",
			"동선 정리를 다시 요청");
		List<CoursePlanResponseDto.Place> places = plan.get().days().getFirst().places();
		assertThat(places).extracting(CoursePlanResponseDto.Place::placeId).containsExactly(11L, 13L, 14L, 12L);
		assertThat(places).extracting(CoursePlanResponseDto.Place::section).containsExactly(CourseSection.MORNING,
			CourseSection.LUNCH, CourseSection.LUNCH, CourseSection.LUNCH);
		assertThat(places.getFirst().reason()).isNull();
		assertThat(places.get(1).reason()).contains("약 883m");
		assertThat(tools().restoreRoute(7L, 3L, result.days())).isEqualTo(plan.get());
	}

	/** 저녁 장소는 저녁에 남기고 숙소는 마지막에 둔다. 구간이 그대로면 등록 버튼이 없다고 알려 준다 */
	@Test
	void proposeRouteSameSectionTest() {
		givenTrip();
		givenCourses(course(1, coursePlace(11L, CourseSection.MORNING, "TOUR", 1),
			coursePlace(12L, CourseSection.MORNING, "TOUR", 0), coursePlace(13L, CourseSection.DINNER, "TOUR", 3),
			coursePlace(14L, CourseSection.DINNER, "TOUR", 2), coursePlace(15L, CourseSection.DINNER, "LODGING", 0)));

		CoursePlanTools.RouteResult result = tools().proposeRoute(List.of(new CoursePlanTools.RouteDay(1, List.of(
			new CoursePlanTools.RoutePlace(11L, CourseSection.MORNING),
			new CoursePlanTools.RoutePlace(12L, CourseSection.MORNING),
			new CoursePlanTools.RoutePlace(15L, CourseSection.DINNER),
			new CoursePlanTools.RoutePlace(13L, CourseSection.DINNER),
			new CoursePlanTools.RoutePlace(14L, CourseSection.DINNER)))), context);

		assertThat(result.shown()).isTrue();
		assertThat(result.message()).contains("등록 버튼이 없습니다").doesNotContain("새 일정으로 교체");
		assertThat(plan.get().days().getFirst().places()).extracting(CoursePlanResponseDto.Place::placeId)
			.startsWith(12L, 11L).endsWith(15L);
	}

	/** 장소가 빠지거나 더해지거나 구간이 없으면 거절한다. 교체할 때 빠진 장소가 지워지기 때문이다 */
	@Test
	void proposeRouteRejectTest() {
		givenTrip();
		givenCourses(course(1, coursePlace(11L, CourseSection.DINNER, "TOUR", 0),
			coursePlace(12L, CourseSection.DINNER, "TOUR", 1)));
		CoursePlanTools.RoutePlace first = new CoursePlanTools.RoutePlace(11L, CourseSection.MORNING);
		CoursePlanTools.RoutePlace second = new CoursePlanTools.RoutePlace(12L, CourseSection.LUNCH);

		for (List<CoursePlanTools.RoutePlace> wrong : List.of(List.of(first), List.of(first, first),
			List.of(first, second, new CoursePlanTools.RoutePlace(99L, CourseSection.DINNER)),
			List.of(first, new CoursePlanTools.RoutePlace(12L, null)))) {
			CoursePlanTools.RouteResult result = tools().proposeRoute(
				List.of(new CoursePlanTools.RouteDay(1, wrong)), context);
			assertThat(result.shown()).isFalse();
			assertThat(result.message()).contains("빠짐없이");
		}
		assertThat(tools().proposeRoute(List.of(new CoursePlanTools.RouteDay(9, List.of(first))), context).shown())
			.isFalse();
		assertThat(plan.get()).isNull();
	}

	/** 등록할 수 없는 일차와 이미 짧은 일차는 빼고 이유를 알려 준다. 10곳인 일차도 가장 짧은 순서를 찾는다 */
	@Test
	void proposeRouteSkipDayTest() {
		givenTrip();
		long[] shuffled = {25L, 21L, 29L, 23L, 20L, 27L, 22L, 28L, 24L, 26L};
		givenCourses(
			course(1, LongStream.range(40, 51).mapToObj(id -> coursePlace(id, CourseSection.DINNER, "TOUR", id))
				.toArray(GetCoursePlaceResponseDto[]::new)),
			course(2, coursePlace(31L, CourseSection.DINNER, "TOUR", 0)),
			course(3, coursePlace(11L, CourseSection.DINNER, "TOUR", 0),
				coursePlace(12L, CourseSection.DINNER, "TOUR", 1)),
			course(4, LongStream.of(shuffled).mapToObj(id -> coursePlace(id, CourseSection.DINNER, "TOUR", id))
				.toArray(GetCoursePlaceResponseDto[]::new)));
		givenPlace(31L, 2L);

		CoursePlanTools.RouteResult result = tools().proposeRoute(List.of(
			new CoursePlanTools.RouteDay(1, List.of()), new CoursePlanTools.RouteDay(2, List.of()),
			new CoursePlanTools.RouteDay(3, List.of(new CoursePlanTools.RoutePlace(11L, CourseSection.MORNING),
				new CoursePlanTools.RoutePlace(12L, CourseSection.LUNCH))),
			new CoursePlanTools.RouteDay(4, LongStream.of(shuffled)
				.mapToObj(id -> new CoursePlanTools.RoutePlace(id, CourseSection.LUNCH)).toList())), context);

		assertThat(result.shown()).isTrue();
		assertThat(result.message()).contains("1일차는 장소가 10곳이 넘어", "2일차는 여행 지역 밖", "3일차는 지금 순서보다",
			"4일차는 직선거리");
		assertThat(plan.get().days()).singleElement().satisfies(day -> {
			assertThat(day.day()).isEqualTo(4);
			assertThat(day.places()).extracting(CoursePlanResponseDto.Place::placeId)
				.isIn(LongStream.range(20, 30).boxed().toList(),
					LongStream.range(20, 30).map(id -> 49 - id).boxed().toList());
		});
	}

	/** 정리할 일차가 하나도 없으면 카드를 띄우지 않고, 카드를 받은 뒤 장소가 바뀌었으면 다시 만들지 않는다 */
	@Test
	void restoreRouteChangedTest() {
		givenTrip();
		GetCoursePlaceResponseDto first = coursePlace(11L, CourseSection.DINNER, "TOUR", 0);
		GetCoursePlaceResponseDto second = coursePlace(12L, CourseSection.DINNER, "TOUR", 1);
		givenCourses(course(1, first, second));

		CoursePlanTools.RouteResult result = tools().proposeRoute(List.of(new CoursePlanTools.RouteDay(1, List.of(
			new CoursePlanTools.RoutePlace(11L, CourseSection.MORNING),
			new CoursePlanTools.RoutePlace(12L, CourseSection.LUNCH)))), context);
		assertThat(result.shown()).isFalse();
		assertThat(result.message()).contains("다시 부르지 말고");
		assertThat(plan.get()).isNull();

		List<CoursePlanTools.DayPlan> saved = List.of(new CoursePlanTools.DayPlan(1, List.of(
			new CoursePlanTools.PlanPlace(12L, CourseSection.MORNING, null),
			new CoursePlanTools.PlanPlace(11L, CourseSection.LUNCH, null))));
		assertThat(tools().restoreRoute(7L, 3L, saved)).isNotNull();
		givenCourses(course(1, first, second, coursePlace(13L, CourseSection.DINNER, "TOUR", 2)));
		assertThat(tools().restoreRoute(7L, 3L, saved)).isNull();
		givenCourses();
		assertThat(tools().restoreRoute(7L, 3L, saved)).isNull();
	}

	private CoursePlanTools tools() {
		return new CoursePlanTools(tripService, courseService, placeService, bookmarkService);
	}

	private GetBookmarksResponseDto bookmark(Long placeId, Long categoryId, Long regionId) {
		return new GetBookmarksResponseDto(placeId, placeId, categoryId, regionId, null, "장소" + placeId, null, null, "주소",
			null, null, null, null, null);
	}

	private void givenCourses(GetCourseResponseDto... courses) {
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(courses));
	}

	private GetCourseResponseDto course(int day, GetCoursePlaceResponseDto... places) {
		return new GetCourseResponseDto(100L + day, day, null, 0L, List.of(places));
	}

	/** 한 줄로 늘어선 장소. distance가 1 차이 나면 약 883m 떨어져 있다 */
	private GetCoursePlaceResponseDto coursePlace(Long placeId, CourseSection section, String category, long distance) {
		givenPlace(placeId, 1L);
		return new GetCoursePlaceResponseDto(placeId, section, 1, null, new GetCoursePlaceInfoResponseDto(placeId,
			"장소" + placeId, category, null, new BigDecimal("127").add(BigDecimal.valueOf(distance, 2)),
			new BigDecimal("37.5"), null));
	}

	private void givenTrip() {
		when(tripService.getTripDetail(7L, 3L)).thenReturn(
			new GetTripDetailResponseDto(3L, "여행", 1, null, null, 1L, "서울", null, null, List.of()));
		when(courseService.getCourses(3L, 7L)).thenReturn(
			List.of(new GetCourseResponseDto(100L, 1, null, 0L, List.of())));
	}

	private void givenPlace(Long placeId, Long regionId) {
		Region region = mock(Region.class);
		when(region.getId()).thenReturn(regionId);
		Place place = mock(Place.class);
		when(place.getRegion()).thenReturn(region);
		when(placeService.getPlace(placeId)).thenReturn(place);
	}
}
