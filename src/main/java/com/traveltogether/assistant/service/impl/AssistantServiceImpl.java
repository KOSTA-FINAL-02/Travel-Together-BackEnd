package com.traveltogether.assistant.service.impl;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.assistant.dto.request.CreateAssistantMessageRequestDto;
import com.traveltogether.assistant.dto.response.CoursePlanResponseDto;
import com.traveltogether.assistant.dto.response.CreateAssistantMessageResponseDto;
import com.traveltogether.assistant.dto.response.GetAssistantMessageResponseDto;
import com.traveltogether.assistant.dto.response.RecommendedPlaceResponseDto;
import com.traveltogether.assistant.service.AssistantService;
import com.traveltogether.assistant.tool.AssistantToolContext;
import com.traveltogether.assistant.tool.CoursePlanTools;
import com.traveltogether.assistant.tool.PlaceTools;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class AssistantServiceImpl implements AssistantService {

	private final ChatClient assistantChatClient;
	private final TripService tripService;
	private final SessionService sessionService;
	private final CoursePlanTools coursePlanTools;
	private final JsonMapper jsonMapper;

	// 모델 응답을 기다리는 동안 DB 연결을 잡지 않도록 트랜잭션을 걸지 않는다
	@Override
	public CreateAssistantMessageResponseDto createAssistantMessage(Long memberId, Long tripId,
		CreateAssistantMessageRequestDto request) {

		tripService.validateTripMember(memberId, tripId);

		AtomicReference<CoursePlanResponseDto> coursePlan = new AtomicReference<>();
		AtomicReference<List<PlaceTools.Recommendation>> recommendations = new AtomicReference<>();
		String answer;
		try {
			answer = assistantChatClient.prompt()
				.user(request.content())
				.advisors(advisor -> advisor.param(MemoryAdvisor.CONVERSATION_ID, sessionId(memberId, tripId)))
				.toolContext(Map.of(AssistantToolContext.MEMBER_ID, memberId, AssistantToolContext.TRIP_ID, tripId,
					AssistantToolContext.COURSE_PLAN, coursePlan,
					AssistantToolContext.RECOMMENDATIONS, recommendations))
				.call()
				.content();
		} finally {
			deleteIfLeft(memberId, tripId);
		}

		return CreateAssistantMessageResponseDto.of(toPlainText(answer), coursePlan.get(),
			RecommendedPlaceResponseDto.listOf(recommendations.get()));
	}

	@Override
	public List<GetAssistantMessageResponseDto> getAssistantMessages(Long memberId, Long tripId) {
		tripService.validateTripMember(memberId, tripId);
		String sessionId = sessionId(memberId, tripId);
		if (sessionService.findById(sessionId) == null) {
			return List.of();
		}

		List<GetAssistantMessageResponseDto> messages = new ArrayList<>();
		// 도구 호출 id별 일정 인자. 도구가 카드를 보여 줬다고 답한 것만 다음 답에 붙인다
		Map<String, String> proposals = new HashMap<>();
		String shownArguments = null;
		// 동선 정리는 서버가 순서를 정하므로, 모델이 보낸 인자가 아니라 도구 결과의 일정을 붙인다
		List<CoursePlanTools.DayPlan> shownRoute = null;
		// 추천은 그때 보여 준 결과를 그대로 다시 붙인다
		List<RecommendedPlaceResponseDto> recommended = null;
		for (SessionEvent event : sessionService.getEvents(sessionId)) {
			if (event.getMessage() instanceof ToolResponseMessage tool) {
				for (ToolResponseMessage.ToolResponse response : tool.getResponses()) {
					if ("recommendNearCourse".equals(response.name())) {
						List<RecommendedPlaceResponseDto> found = restoreRecommendations(response.responseData());
						recommended = found != null ? found : recommended;
					}
					if ("proposeRoute".equals(response.name())) {
						List<CoursePlanTools.DayPlan> found = readRoute(response.responseData());
						if (found != null) {
							shownRoute = found;
							shownArguments = null;
						}
					}
					String arguments = proposals.remove(response.id());
					if (arguments != null && response.responseData().contains("\"shown\":true")) {
						shownArguments = arguments;
						shownRoute = null;
					}
				}
				continue;
			}
			if (event.getMessage() instanceof AssistantMessage assistant) {
				assistant.getToolCalls().stream()
					.filter(call -> "proposeCourse".equals(call.name()))
					.forEach(call -> proposals.put(call.id(), call.arguments()));
				// 도구를 부르며 한 중간 말은 생성 API의 답에 없으므로 보여 주지 않고, 카드는 마지막 답에 붙인다
				if (assistant.hasToolCalls()) {
					continue;
				}
			}

			MessageType type = event.getMessage().getMessageType();
			String text = event.getMessage().getText();
			if ((type != MessageType.USER && type != MessageType.ASSISTANT) || text == null || text.isBlank()) {
				continue;
			}
			boolean isMine = type == MessageType.USER;
			CoursePlanResponseDto plan = null;
			if (!isMine && shownArguments != null) {
				plan = restoreCoursePlan(memberId, tripId, shownArguments);
			} else if (!isMine && shownRoute != null) {
				plan = coursePlanTools.restoreRoute(memberId, tripId, shownRoute);
			}
			shownArguments = null;
			shownRoute = null;
			List<RecommendedPlaceResponseDto> places = isMine ? null : recommended;
			recommended = null;
			messages.add(new GetAssistantMessageResponseDto(event.getId(), isMine, isMine ? text : toPlainText(text),
				event.getTimestamp(), plan, places));
		}
		return messages;
	}

	/** 도구 결과를 읽지 못하면(도구 실패 메시지 등) 카드 없이 보여 준다 */
	private List<RecommendedPlaceResponseDto> restoreRecommendations(String responseData) {
		try {
			return RecommendedPlaceResponseDto.listOf(
				jsonMapper.readValue(responseData, PlaceTools.RecommendResult.class).places());
		} catch (JacksonException e) {
			return null;
		}
	}

	/** 카드를 보여 주지 않았거나 도구 결과를 읽지 못하면 null */
	private List<CoursePlanTools.DayPlan> readRoute(String responseData) {
		try {
			CoursePlanTools.RouteResult result = jsonMapper.readValue(responseData, CoursePlanTools.RouteResult.class);
			return result.shown() ? result.days() : null;
		} catch (JacksonException e) {
			return null;
		}
	}

	private CoursePlanResponseDto restoreCoursePlan(Long memberId, Long tripId, String arguments) {
		ProposeArguments proposal = jsonMapper.readValue(arguments, ProposeArguments.class);
		return coursePlanTools.restoreCoursePlan(memberId, tripId, proposal.days());
	}

	@Override
	@Transactional
	public void deleteAssistantMessages(Long memberId, Long tripId) {
		sessionService.delete(sessionId(memberId, tripId));
	}

	@Override
	@Transactional
	public int deleteExpiredAssistantMessages() {
		return sessionService.deleteExpiredSessions(Instant.now());
	}

	// 모델 응답을 기다리는 사이에 탈퇴·강퇴됐으면, 삭제 뒤에 다시 저장된 대화를 지우고 거부한다
	private void deleteIfLeft(Long memberId, Long tripId) {
		try {
			tripService.validateTripMember(memberId, tripId);
		} catch (CustomException e) {
			sessionService.delete(sessionId(memberId, tripId));
			throw e;
		}
	}

	/** 앱은 글자를 그대로 보여 주므로, 지시문을 어기고 쓴 굵게·코드·제목 기호를 지운다 */
	private String toPlainText(String answer) {
		return answer == null ? null : answer.replace("**", "").replace("`", "").replaceAll("(?m)^#{1,6} ", "");
	}

	private String sessionId(Long memberId, Long tripId) {
		return tripId + ":" + memberId;
	}

	/** proposeCourse 도구의 인자 */
	private record ProposeArguments(List<CoursePlanTools.DayPlan> days) {
	}
}
