package com.traveltogether.course.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}/courses")
public class CourseController {

	private final CourseService courseService;

	/**
	 * 여행의 모든 일차 코스 조회
	 */
	@GetMapping
	public ResponseEntity<BaseResponseDto<List<GetCourseResponseDto>>> getCourses(
		@PathVariable("trip_id") Long tripId,
		@AuthenticationPrincipal CustomMemberDetails member) {

		return BaseResponseDto.ok(courseService.getCourses(tripId, member.memberId()));
	}
}
