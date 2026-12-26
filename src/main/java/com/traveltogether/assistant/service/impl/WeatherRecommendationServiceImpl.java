package com.traveltogether.assistant.service.impl;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.traveltogether.assistant.event.WeatherRecommendedEvent;
import com.traveltogether.assistant.service.WeatherRecommendationService;
import com.traveltogether.assistant.tool.PlaceEnvironment;
import com.traveltogether.assistant.tool.PlaceTools;
import com.traveltogether.course.dto.response.GetCoursePlaceInfoResponseDto;
import com.traveltogether.course.dto.response.GetCoursePlaceResponseDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.dto.response.GetDatedCourseResponseDto;
import com.traveltogether.course.service.DatedCourseService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.weather.client.WeatherGrid;
import com.traveltogether.weather.enums.OutdoorHazard;
import com.traveltogether.weather.service.WeatherService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class WeatherRecommendationServiceImpl implements WeatherRecommendationService {

	/** 대화를 다시 볼 때 추천 카드를 붙이는 도구 이름 */
	private static final String TOOL_NAME = "recommendNearCourse";
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("M월 d일(E)", Locale.KOREAN);

	private final DatedCourseService datedCourseService;
	private final WeatherService weatherService;
	private final TripMemberService tripMemberService;
	private final MemberService memberService;
	private final PlaceTools placeTools;
	private final SessionService sessionService;
	private final TransactionTemplate transactionTemplate;
	private final ApplicationEventPublisher eventPublisher;
	private final JsonMapper jsonMapper;

	// 예보를 기다리는 동안 DB 연결을 잡지 않도록 저장할 때만 트랜잭션을 연다
	@Override
	public void createWeatherRecommendations(LocalDate today) {
		for (GetDatedCourseResponseDto dated : datedCourseService.getCoursesByDates(
			List.of(today.plusDays(2), today.plusDays(3)))) {
			try {
				recommend(dated.tripId(), dated.course(), today);
			} catch (RuntimeException e) {
				// 한 여행이 실패해도 다음 여행은 확인한다
				log.warn("[WEATHER] RECOMMEND FAILED courseId={}", dated.course().courseId(), e);
			}
		}
	}

	private void recommend(Long tripId, GetCourseResponseDto course, LocalDate today) {
		List<GetCoursePlaceResponseDto> outdoorPlaces = course.places().stream()
			.filter(coursePlace -> PlaceEnvironment.isOutdoor(coursePlace.place()))
			.toList();
		if (outdoorPlaces.isEmpty() || getMemberIds(tripId).isEmpty()) {
			return;
		}

		// 하루에도 멀리 떨어진 곳을 갈 수 있어 모두 확인한다. 예보가 같은 격자는 한 번만 조회한다
		Map<WeatherGrid, Optional<OutdoorHazard>> hazards = new HashMap<>();
		List<GetCoursePlaceResponseDto> hazardPlaces = outdoorPlaces.stream()
			.filter(coursePlace -> {
				GetCoursePlaceInfoResponseDto place = coursePlace.place();
				return hazards.computeIfAbsent(WeatherGrid.from(place.x(), place.y()),
					grid -> weatherService.getOutdoorHazard(place.x(), place.y(), today, course.date())).isPresent();
			})
			.toList();
		if (hazardPlaces.isEmpty()) {
			return;
		}
		// 장소마다 이유가 다르면 먼저 적힌 것(비, 눈, 심한 더위·추위, 더위·추위 순서)을 알린다
		OutdoorHazard hazard = hazards.values().stream().flatMap(Optional::stream).min(Comparator.naturalOrder())
			.orElseThrow();
		PlaceTools.RecommendResult result = recommendIndoor(tripId,
			new GetCourseResponseDto(course.courseId(), course.day(), course.date(), course.version(), hazardPlaces));
		if (result == null || result.places().isEmpty()) {
			return;
		}

		String forecast = "%s %d일차에 %s 것 같아요.".formatted(course.date().format(DATE_FORMAT), course.day(),
			hazard.getDescription());
		String toolResult = jsonMapper.writeValueAsString(result);
		// 여러 명을 함께 잠그면 방장을 넘기는 탈퇴와 서로 기다릴 수 있어 한 명씩 저장한다
		for (Long memberId : getMemberIds(tripId)) {
			transactionTemplate.executeWithoutResult(status -> {
				// 나가기·강퇴·탈퇴의 정리가 끝난 뒤에 저장하지 않도록, 회원을 잠근 다음 아직 참여 중인지 확인한다
				if (!memberService.lockMember(memberId) || !getMemberIds(tripId).contains(memberId)) {
					return;
				}
				if (saveMessage(tripId, memberId, course,
					forecast + " 야외 일정 근처에서 대신 갈 만한 실내 장소를 찾아봤어요.", toolResult)) {
					eventPublisher.publishEvent(new WeatherRecommendedEvent(tripId, course.courseId(), memberId,
						forecast + " 티티가 실내 장소를 추천했어요."));
				}
			});
		}
	}

	/**
	 * 장소 조회에는 참여 중인 멤버가 필요하다. 예보를 기다리는 동안 나간 멤버가 있을 수 있어 목록을 새로 읽고,
	 * 그사이 또 나갔으면 다음 멤버로 찾는다. 남은 멤버가 없으면 null
	 */
	private PlaceTools.RecommendResult recommendIndoor(Long tripId, GetCourseResponseDto outdoorCourse) {
		for (Long memberId : getMemberIds(tripId)) {
			try {
				return placeTools.recommendIndoor(memberId, tripId, outdoorCourse);
			} catch (CustomException e) {
				if (e.getErrorCode() != ErrorCode.FORBIDDEN) {
					throw e;
				}
			}
		}
		return null;
	}

	/** 비서가 도구를 불러 추천한 것과 같은 모양으로 남긴다. 이미 남긴 추천이면 false */
	private boolean saveMessage(Long tripId, Long memberId, GetCourseResponseDto course, String content,
		String toolResult) {

		String sessionId = AssistantServiceImpl.sessionId(memberId, tripId);
		// 앱도 weather-{course_id}-로 시작하는지 보고 아직 받지 않은 추천인지 확인한다
		String eventId = "weather-%d-%s-%d".formatted(course.courseId(), course.date(), memberId);
		sessionService.findOrCreate(CreateSessionRequest.builder().id(sessionId).build());
		if (sessionService.getEvents(sessionId).stream().anyMatch(event -> event.getId().equals(eventId))) {
			return false;
		}

		String callId = "weather-" + course.courseId();
		sessionService.appendMessage(sessionId, AssistantMessage.builder()
			.content("")
			.toolCalls(List.of(new AssistantMessage.ToolCall(callId, "function", TOOL_NAME,
				"{\"day\":%d}".formatted(course.day()))))
			.build());
		sessionService.appendMessage(sessionId, ToolResponseMessage.builder()
			.responses(List.of(new ToolResponseMessage.ToolResponse(callId, TOOL_NAME, toolResult)))
			.build());
		sessionService.appendEvent(SessionEvent.builder()
			.id(eventId)
			.sessionId(sessionId)
			.message(new AssistantMessage(content))
			.build());
		return true;
	}

	private List<Long> getMemberIds(Long tripId) {
		return tripMemberService.getActiveTripMembers(tripId).stream()
			.map(tripMember -> tripMember.getMember().getId())
			.toList();
	}
}
