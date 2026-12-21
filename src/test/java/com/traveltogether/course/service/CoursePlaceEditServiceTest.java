package com.traveltogether.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.traveltogether.course.dto.request.CreateCoursePlanRequestDto;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.traveltogether.course.entity.Course;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.course.repository.CoursePlaceRepository;
import com.traveltogether.course.repository.CourseRepository;
import com.traveltogether.course.service.impl.CoursePlaceEditServiceImpl;
import com.traveltogether.expense.service.ExpenseQueryService;
import com.traveltogether.place.entity.Category;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.service.TripMemberService;

class CoursePlaceEditServiceTest {

	/** 요청한 구간에 담고, 구간마다 순번이 1부터 이어진다 */
	@Test
	void createCoursePlanTest() {
		CourseRepository courseRepository = mock(CourseRepository.class);
		PlaceService placeService = mock(PlaceService.class);
		Course course = Course.builder().day(1).build();
		when(courseRepository.findWithLockByIdAndTripId(100L, 3L)).thenReturn(Optional.of(course));
		for (long id : new long[] {11L, 12L, 13L}) {
			Place place = mock(Place.class);
			when(place.getId()).thenReturn(id);
			Category category = mock(Category.class);
			when(category.getCode()).thenReturn(CategoryCode.FOOD);
			when(place.getCategory()).thenReturn(category);
			when(placeService.getPlace(id)).thenReturn(place);
		}

		new CoursePlaceEditServiceImpl(courseRepository, mock(CoursePlaceRepository.class),
			mock(TripMemberService.class), placeService, mock(BookmarkService.class), mock(ExpenseQueryService.class))
			.createCoursePlan(3L, 7L, new CreateCoursePlanRequestDto(List.of(new CreateCoursePlanRequestDto.Day(100L,
                                                                                                                List.of(new CreateCoursePlanRequestDto.Place(11L, CourseSection.MORNING),
					new CreateCoursePlanRequestDto.Place(12L, CourseSection.LUNCH),
					new CreateCoursePlanRequestDto.Place(13L, CourseSection.LUNCH))))));

		assertThat(course.getCoursePlaces())
			.extracting(place -> place.getPlace().getId(), place -> place.getSection(), place -> place.getPosition())
			.containsExactly(
				org.assertj.core.groups.Tuple.tuple(11L, CourseSection.MORNING, 1),
				org.assertj.core.groups.Tuple.tuple(12L, CourseSection.LUNCH, 1),
				org.assertj.core.groups.Tuple.tuple(13L, CourseSection.LUNCH, 2));
	}
}
