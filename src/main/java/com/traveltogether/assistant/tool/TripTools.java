package com.traveltogether.assistant.tool;

import java.time.LocalDate;
import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.trip.dto.response.GetTripDetailResponseDto;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;

/** 여행과 코스를 읽는 도구 */
@Component
@RequiredArgsConstructor
public class TripTools {

	private final TripService tripService;
	private final CourseService courseService;

	@Tool(description = "현재 여행의 이름, 지역, 날짜, 인원수를 조회한다")
	public TripSummary getTrip(ToolContext context) {
		GetTripDetailResponseDto trip = tripService.getTripDetail(
			AssistantToolContext.memberId(context), AssistantToolContext.tripId(context));
		// 초대 코드와 닉네임은 답변에 필요 없어 모델에 보내지 않는다
		return new TripSummary(trip.tripName(), trip.regionName(), trip.startDate(), trip.endDate(),
			trip.tripMembers().size());
	}

	@Tool(description = "현재 여행의 일차별 코스와 담긴 장소(구간, 순서, 좌표)를 조회한다")
	public List<GetCourseResponseDto> getCourses(ToolContext context) {
		return courseService.getCourses(
			AssistantToolContext.tripId(context), AssistantToolContext.memberId(context));
	}

	public record TripSummary(String tripName, String regionName, LocalDate startDate, LocalDate endDate,
		int memberCount) {
	}
}
