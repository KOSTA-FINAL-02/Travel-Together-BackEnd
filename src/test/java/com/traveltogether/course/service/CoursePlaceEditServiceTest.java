package com.traveltogether.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.traveltogether.course.dto.request.CreateCoursePlanRequestDto;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.traveltogether.course.entity.Course;
import com.traveltogether.course.entity.CoursePlace;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.course.repository.CoursePlaceRepository;
import com.traveltogether.course.repository.CourseRepository;
import com.traveltogether.course.service.impl.CoursePlaceEditServiceImpl;
import com.traveltogether.expense.service.ExpenseQueryService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.entity.Region;
import com.traveltogether.place.entity.Category;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;

class CoursePlaceEditServiceTest {

	private static final LocalDate DATE = LocalDate.of(2026, 12, 23);

	private final CourseRepository courseRepository = mock(CourseRepository.class);
	private final PlaceService placeService = mock(PlaceService.class);
	private final TripService tripService = mock(TripService.class);
	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final ExpenseQueryService expenseQueryService = mock(ExpenseQueryService.class);
	private final Course course = Course.builder().day(1).build();
	private boolean replace;

	/** 일차를 잠그는 사이 탈퇴·강퇴가 커밋되면(첫 확인은 통과, 잠금 뒤 확인에서 멤버 아님) 아무것도 담지 않는다 */
	@Test
	void createCoursePlanRevokedWhileLockingTest() {
		givenPlan(1L);
		when(tripMemberService.getActiveTripMember(3L, 7L))
			.thenReturn(null)
			.thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> register(DATE))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		assertThat(course.getCoursePlaces()).isEmpty();
	}

	/** 요청한 구간에 담고, 구간마다 순번이 1부터 이어진다 */
	@Test
	void createCoursePlanTest() {
		givenPlan(1L);

		register(DATE);

		assertThat(course.getCoursePlaces())
			.extracting(place -> place.getPlace().getId(), place -> place.getSection(), place -> place.getPosition())
			.containsExactly(
				org.assertj.core.groups.Tuple.tuple(11L, CourseSection.MORNING, 1),
				org.assertj.core.groups.Tuple.tuple(12L, CourseSection.LUNCH, 1),
				org.assertj.core.groups.Tuple.tuple(13L, CourseSection.LUNCH, 2));
	}

	/** 추가는 일차에 이미 담긴 장소를 다시 넣지 않고 다른 장소는 남긴다 */
	@Test
	void createCoursePlanSkipRegisteredTest() {
		givenPlan(1L);
		givenRegistered(1L, 11L, "메모");
		givenRegistered(2L, 14L, null);

		register(DATE);

		assertThat(course.getCoursePlaces())
			.extracting(place -> place.getPlace().getId())
			.containsExactlyInAnyOrder(11L, 14L, 12L, 13L);
	}

	/** 교체는 새 일정에 없는 장소를 지우고, 겹치는 장소의 메모와 지출이 연결된 장소는 남긴다 */
	@Test
	void createCoursePlanReplaceTest() {
		givenPlan(1L);
		givenRegistered(1L, 13L, "메모");
		givenRegistered(2L, 14L, null);
		givenRegistered(3L, 15L, null);
		when(expenseQueryService.existsExpenseByCoursePlaceId(3L)).thenReturn(true);
		replace = true;

		register(DATE);

		assertThat(course.getCoursePlaces())
			.extracting(place -> place.getPlace().getId(), place -> place.getSection(), place -> place.getPosition(),
				place -> place.getDescription())
			.containsExactlyInAnyOrder(
				org.assertj.core.groups.Tuple.tuple(11L, CourseSection.MORNING, 1, null),
				org.assertj.core.groups.Tuple.tuple(12L, CourseSection.LUNCH, 1, null),
				org.assertj.core.groups.Tuple.tuple(13L, CourseSection.LUNCH, 2, "메모"),
				org.assertj.core.groups.Tuple.tuple(15L, CourseSection.DINNER, 1, null));
	}

	/** 같은 장소를 두 번 담은 일차는 방문 순서대로 짝지어, 같은 요청을 다시 보내도 메모와 지출이 원래 방문에 남는다 */
	@Test
	void createCoursePlanReplaceRepeatedPlaceTest() {
		givenPlan(1L);
		givenRegistered(1L, 13L, null, CourseSection.MORNING, 2);
		givenRegistered(2L, 13L, null, CourseSection.DINNER, 1);
		replace = true;
		List<CreateCoursePlanRequestDto.Place> places = List.of(
			new CreateCoursePlanRequestDto.Place(11L, CourseSection.LUNCH),
			new CreateCoursePlanRequestDto.Place(13L, CourseSection.LUNCH),
			new CreateCoursePlanRequestDto.Place(13L, CourseSection.DINNER));

		for (int i = 0; i < 2; i++) {
			register(DATE, places);

			assertThat(course.getCoursePlaces())
				.filteredOn(place -> place.getPlace().getId() == 13L)
				.extracting(place -> place.getId(), place -> place.getSection(), place -> place.getPosition())
				.containsExactlyInAnyOrder(
					org.assertj.core.groups.Tuple.tuple(1L, CourseSection.LUNCH, 2),
					org.assertj.core.groups.Tuple.tuple(2L, CourseSection.DINNER, 1));
		}
	}

	private void givenRegistered(long coursePlaceId, long placeId, String description) {
		givenRegistered(coursePlaceId, placeId, description, CourseSection.DINNER, (int)coursePlaceId);
	}

	private void givenRegistered(long coursePlaceId, long placeId, String description, CourseSection section,
		int position) {
		Place place = mock(Place.class);
		when(place.getId()).thenReturn(placeId);
		Category category = mock(Category.class);
		when(category.getCode()).thenReturn(CategoryCode.FOOD);
		when(place.getCategory()).thenReturn(category);
		CoursePlace coursePlace = CoursePlace.builder()
			.place(place)
			.section(section)
			.position(position)
			.description(description)
			.build();
		ReflectionTestUtils.setField(coursePlace, "id", coursePlaceId);
		course.addCoursePlace(coursePlace);
	}

	/** 카드를 만든 뒤 여행 날짜가 바뀌었으면 담지 않는다 */
	@Test
	void createCoursePlanChangedDateTest() {
		givenPlan(1L);

		assertOutdated(DATE.minusDays(7));
	}

	/** 카드를 만든 뒤 여행 지역이 바뀌었으면 담지 않는다 */
	@Test
	void createCoursePlanChangedRegionTest() {
		givenPlan(2L);

		assertOutdated(DATE);
	}

	private void assertOutdated(LocalDate confirmedDate) {
		assertThatThrownBy(() -> register(confirmedDate))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.COURSE_PLAN_OUTDATED));
		assertThat(course.getCoursePlaces()).isEmpty();
	}

	/** 장소는 모두 1번 지역이고, 여행의 지금 지역은 tripRegionId다 */
	private void givenPlan(long tripRegionId) {
		course.updateDate(DATE);
		when(courseRepository.findWithLockByIdAndTripId(100L, 3L)).thenReturn(Optional.of(course));
		when(tripService.getRegionIdForUpdateCheck(3L)).thenReturn(tripRegionId);
		Region region = mock(Region.class);
		when(region.getId()).thenReturn(1L);
		for (long id : new long[] {11L, 12L, 13L}) {
			Place place = mock(Place.class);
			when(place.getId()).thenReturn(id);
			when(place.getRegion()).thenReturn(region);
			Category category = mock(Category.class);
			when(category.getCode()).thenReturn(CategoryCode.FOOD);
			when(place.getCategory()).thenReturn(category);
			when(placeService.getPlace(id)).thenReturn(place);
		}
	}

	private void register(LocalDate confirmedDate) {
		register(confirmedDate, List.of(new CreateCoursePlanRequestDto.Place(11L, CourseSection.MORNING),
			new CreateCoursePlanRequestDto.Place(12L, CourseSection.LUNCH),
			new CreateCoursePlanRequestDto.Place(13L, CourseSection.LUNCH)));
	}

	private void register(LocalDate confirmedDate, List<CreateCoursePlanRequestDto.Place> places) {
		new CoursePlaceEditServiceImpl(courseRepository, mock(CoursePlaceRepository.class),
			tripMemberService, placeService, mock(BookmarkService.class), expenseQueryService,
			tripService, mock(ApplicationEventPublisher.class))
			.createCoursePlan(3L, 7L, new CreateCoursePlanRequestDto(List.of(new CreateCoursePlanRequestDto.Day(100L,
				confirmedDate, places)), replace));
	}
}
