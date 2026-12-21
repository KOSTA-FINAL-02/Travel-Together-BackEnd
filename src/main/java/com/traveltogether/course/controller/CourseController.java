package com.traveltogether.course.controller;

import java.util.List;

import com.traveltogether.course.dto.request.CreateCoursePlanRequestDto;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.course.dto.request.CreateCoursePlacesRequestDto;
import com.traveltogether.course.dto.request.UpdateCoursePlaceRequestDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.service.CoursePlaceEditService;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}/courses")
public class CourseController {

	private final CourseService courseService;
	private final CoursePlaceEditService coursePlaceEditService;

	/**
	 * 여행의 모든 일차 코스 조회
	 */
	@GetMapping
	public ResponseEntity<BaseResponseDto<List<GetCourseResponseDto>>> getCourses(
		@PathVariable("trip_id") Long tripId,
		@AuthenticationPrincipal CustomMemberDetails member) {

		return BaseResponseDto.ok(courseService.getCourses(tripId, member.memberId()));
	}

	/**
	 * 일차에 장소 추가. 응답은 추가가 반영된 그 일차 전체다
	 */
	@PostMapping("/{course_id}/places")
	public ResponseEntity<BaseResponseDto<GetCourseResponseDto>> createCoursePlaces(
		@PathVariable("trip_id") Long tripId,
		@PathVariable("course_id") Long courseId,
		@Valid @RequestBody CreateCoursePlacesRequestDto request,
		@AuthenticationPrincipal CustomMemberDetails member) {

		return BaseResponseDto.ok(
			coursePlaceEditService.createCoursePlaces(tripId, courseId, member.memberId(), request));
	}

	/**
	 * 일차에서 장소 삭제. 응답은 삭제가 반영된 그 일차 전체다
	 */
	@DeleteMapping("/{course_id}/places/{course_place_id}")
	public ResponseEntity<BaseResponseDto<GetCourseResponseDto>> deleteCoursePlace(
		@PathVariable("trip_id") Long tripId,
		@PathVariable("course_id") Long courseId,
		@PathVariable("course_place_id") Long coursePlaceId,
		@AuthenticationPrincipal CustomMemberDetails member) {

		return BaseResponseDto.ok(
			coursePlaceEditService.deleteCoursePlace(tripId, courseId, coursePlaceId, member.memberId()));
	}

	/**
	 * 같은 일차 안에서 장소 옮기기. 응답은 옮기기가 반영된 그 일차 전체다
	 */
	@PatchMapping("/{course_id}/places/{course_place_id}")
	public ResponseEntity<BaseResponseDto<GetCourseResponseDto>> updateCoursePlace(
		@PathVariable("trip_id") Long tripId,
		@PathVariable("course_id") Long courseId,
		@PathVariable("course_place_id") Long coursePlaceId,
		@Valid @RequestBody UpdateCoursePlaceRequestDto request,
		@AuthenticationPrincipal CustomMemberDetails member) {

		return BaseResponseDto.ok(
			coursePlaceEditService.updateCoursePlace(tripId, courseId, coursePlaceId, member.memberId(), request));
	}

	/**
	 * 여러 일차에 구간을 정해 장소 추가. 응답은 추가가 반영된 일차들이다
	 */
	@PostMapping("/places")
	public ResponseEntity<BaseResponseDto<List<GetCourseResponseDto>>> createCoursePlan(
			@PathVariable("trip_id") Long tripId,
			@Valid @RequestBody CreateCoursePlanRequestDto request,
			@AuthenticationPrincipal CustomMemberDetails member) {

		return BaseResponseDto.ok(coursePlaceEditService.createCoursePlan(tripId, member.memberId(), request));
	}
}
