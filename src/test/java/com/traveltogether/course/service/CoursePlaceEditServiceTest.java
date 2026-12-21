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

import com.traveltogether.course.entity.Course;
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
	private final Course course = Course.builder().day(1).build();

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
		new CoursePlaceEditServiceImpl(courseRepository, mock(CoursePlaceRepository.class),
			tripMemberService, placeService, mock(BookmarkService.class), mock(ExpenseQueryService.class),
			tripService, mock(ApplicationEventPublisher.class))
			.createCoursePlan(3L, 7L, new CreateCoursePlanRequestDto(List.of(new CreateCoursePlanRequestDto.Day(100L,
				confirmedDate, List.of(new CreateCoursePlanRequestDto.Place(11L, CourseSection.MORNING),
					new CreateCoursePlanRequestDto.Place(12L, CourseSection.LUNCH),
					new CreateCoursePlanRequestDto.Place(13L, CourseSection.LUNCH))))));
	}
}
