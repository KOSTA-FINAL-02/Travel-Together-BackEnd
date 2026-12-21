package com.traveltogether.assistant.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import com.traveltogether.course.dto.response.GetCoursePlaceResponseDto;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import com.traveltogether.assistant.dto.response.CoursePlanResponseDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.entity.Region;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.dto.response.GetTripDetailResponseDto;
import com.traveltogether.trip.service.TripService;

class CoursePlanToolsTest {

	private final TripService tripService = mock(TripService.class);
	private final CourseService courseService = mock(CourseService.class);
	private final PlaceService placeService = mock(PlaceService.class);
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
			new CoursePlanTools.PlanPlace(11L, CourseSection.MORNING, "아침")))), null, context);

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

		assertThat(tools().proposeCourse(List.of(new CoursePlanTools.DayPlan(1, List.of(place))), null, context).shown())
			.isFalse();
		assertThat(tools().proposeCourse(List.of(new CoursePlanTools.DayPlan(9, List.of(place))), null, context).shown())
			.isFalse();
		assertThat(plan.get()).isNull();
	}

	/** 일차 정보가 없는 여행은 다시 시도하지 않게 이유를 알려 준다 */
	@Test
	void proposeCourseWithoutCoursesTest() {
		givenTrip();
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of());

		CoursePlanTools.ProposeResult result = tools().proposeCourse(List.of(new CoursePlanTools.DayPlan(1,
			List.of(new CoursePlanTools.PlanPlace(11L, CourseSection.LUNCH, "점심")))), null, context);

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

		CoursePlanTools.ProposeResult rejected = tools().proposeCourse(firstDayOnly, null, context);

		assertThat(rejected.shown()).isFalse();
		assertThat(rejected.message()).contains("2일차");
		assertThat(tools().proposeCourse(firstDayOnly, true, context).shown()).isTrue();
	}

	/** 같은 장소를 두 번 넣으면 거절하고, 저장해 둔 카드를 다시 만들 때는 받는다 */
	@Test
	void proposeCourseRepeatedPlaceTest() {
		givenTrip();
		givenPlace(11L, 1L);
		List<CoursePlanTools.DayPlan> repeated = List.of(new CoursePlanTools.DayPlan(1, List.of(
			new CoursePlanTools.PlanPlace(11L, CourseSection.LUNCH, "점심"),
			new CoursePlanTools.PlanPlace(11L, CourseSection.DINNER, "저녁"))));

		CoursePlanTools.ProposeResult rejected = tools().proposeCourse(repeated, null, context);

		assertThat(rejected.shown()).isFalse();
		assertThat(rejected.message()).contains("두 번");
		assertThat(tools().restoreCoursePlan(7L, 3L, repeated)).isNotNull();
	}

	/** 등록해서 자리가 모자라진 일차도, 저장해 둔 카드는 다시 만든다. 새 제안은 거절한다 */
	@Test
	void restoreCoursePlanAfterRegisterTest() {
		givenTrip();
		GetCoursePlaceResponseDto registered = mock(GetCoursePlaceResponseDto.class);
		when(courseService.getCourses(3L, 7L)).thenReturn(List.of(
			new GetCourseResponseDto(100L, 1, null, 0L, Collections.nCopies(11, registered))));
		List<CoursePlanTools.PlanPlace> places = new ArrayList<>();
		for (long id = 11L; id <= 20L; id++) {
			givenPlace(id, 1L);
			places.add(new CoursePlanTools.PlanPlace(id, CourseSection.LUNCH, "점심"));
		}
		List<CoursePlanTools.DayPlan> days = List.of(new CoursePlanTools.DayPlan(1, places));

		assertThat(tools().proposeCourse(days, null, context).shown()).isFalse();
		assertThat(tools().restoreCoursePlan(7L, 3L, days)).isNotNull();
	}

	private CoursePlanTools tools() {
		return new CoursePlanTools(tripService, courseService, placeService);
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
