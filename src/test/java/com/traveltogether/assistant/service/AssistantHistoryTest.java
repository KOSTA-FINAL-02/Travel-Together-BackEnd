package com.traveltogether.assistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;

import com.traveltogether.assistant.dto.response.CoursePlanResponseDto;
import com.traveltogether.assistant.dto.response.GetAssistantMessageResponseDto;
import com.traveltogether.assistant.service.impl.AssistantServiceImpl;
import com.traveltogether.assistant.tool.CoursePlanTools;
import com.traveltogether.assistant.tool.PlaceTools;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.trip.service.TripService;

import tools.jackson.databind.json.JsonMapper;

class AssistantHistoryTest {

	/** 질문과 마지막 답만 보여 주고(도구를 부르며 한 말은 빼고), 카드를 띄운 답에는 일정을 다시 붙인다 */
	@Test
	void getAssistantMessagesTest() {
		SessionService sessionService = mock(SessionService.class);
		CoursePlanTools coursePlanTools = mock(CoursePlanTools.class);
		CoursePlanResponseDto plan = new CoursePlanResponseDto(List.of());
		when(coursePlanTools.restoreCoursePlan(eq(7L), eq(3L), any())).thenReturn(plan);
		when(sessionService.findById("3:7")).thenReturn(mock(Session.class));
		AssistantMessage call = AssistantMessage.builder()
			.content("장소를 확인하겠습니다")
			.toolCalls(List.of(new AssistantMessage.ToolCall("c1", "function", "proposeCourse",
				"{\"days\":[{\"day\":1,\"places\":[]}]}")))
			.build();
		ToolResponseMessage response = ToolResponseMessage.builder()
			.responses(List.of(new ToolResponseMessage.ToolResponse("c1", "proposeCourse", "{\"shown\":true}")))
			.build();
		List<SessionEvent> events = List.of(event(new UserMessage("전주 여행")), event(call), event(response),
			event(new AssistantMessage("## 전주\n**`코스에 등록`** 할까요?")));
		when(sessionService.getEvents("3:7")).thenReturn(events);

		List<GetAssistantMessageResponseDto> messages = new AssistantServiceImpl(mock(ChatClient.class),
			mock(TripService.class), sessionService, coursePlanTools, JsonMapper.builder().build())
			.getAssistantMessages(7L, 3L);

		assertThat(messages).extracting(GetAssistantMessageResponseDto::content)
			.containsExactly("전주 여행", "전주\n코스에 등록 할까요?");
		assertThat(messages.getFirst().isMine()).isTrue();
		assertThat(messages.getLast().coursePlan()).isSameAs(plan);
	}

	/** 장소를 추천한 답에는 그때의 도구 결과로 카드를 다시 붙이고, 다른 말에는 붙이지 않는다 */
	@Test
	void getRecommendedPlacesTest() {
		SessionService sessionService = mock(SessionService.class);
		when(sessionService.findById("3:7")).thenReturn(mock(Session.class));
		AssistantMessage call = AssistantMessage.builder()
			.content("")
			.toolCalls(List.of(new AssistantMessage.ToolCall("c1", "function", "recommendNearCourse", "{}")))
			.build();
		String data = JsonMapper.builder().build().writeValueAsString(new PlaceTools.RecommendResult(null,
			List.of(new PlaceTools.Recommendation(11L, "빵집", "주소", null, 2, "경기전", 200, true, 1,
				Map.of("맛있어요", 1L), List.of()))));
		ToolResponseMessage response = ToolResponseMessage.builder()
			.responses(List.of(new ToolResponseMessage.ToolResponse("c1", "recommendNearCourse", data)))
			.build();
		List<SessionEvent> events = List.of(event(new UserMessage("빵집")), event(call), event(response),
			event(new AssistantMessage("가까운 곳이에요.")), event(new UserMessage("고마워")),
			event(new AssistantMessage("네.")));
		when(sessionService.getEvents("3:7")).thenReturn(events);

		List<GetAssistantMessageResponseDto> messages = new AssistantServiceImpl(mock(ChatClient.class),
			mock(TripService.class), sessionService, mock(CoursePlanTools.class), JsonMapper.builder().build())
			.getAssistantMessages(7L, 3L);

		assertThat(messages.get(1).recommendedPlaces()).singleElement()
			.satisfies(place -> {
				assertThat(place.placeName()).isEqualTo("빵집");
				assertThat(place.distanceMeters()).isEqualTo(200);
				assertThat(place.reviewChips()).containsExactly("맛있어요");
			});
		assertThat(messages.getLast().recommendedPlaces()).isNull();
	}

	/** 동선을 정리한 답에는 도구 결과의 일정으로 카드를 다시 붙이고, 카드를 띄우지 않은 답에는 붙이지 않는다 */
	@Test
	void getRouteTest() {
		SessionService sessionService = mock(SessionService.class);
		CoursePlanTools coursePlanTools = mock(CoursePlanTools.class);
		CoursePlanResponseDto plan = new CoursePlanResponseDto(List.of());
		List<CoursePlanTools.DayPlan> days = List.of(new CoursePlanTools.DayPlan(2,
			List.of(new CoursePlanTools.PlanPlace(11L, CourseSection.MORNING, null))));
		when(coursePlanTools.restoreRoute(7L, 3L, days)).thenReturn(plan);
		when(sessionService.findById("3:7")).thenReturn(mock(Session.class));
		List<SessionEvent> events = List.of(event(new UserMessage("동선 정리해줘")),
			event(routeResponse(new CoursePlanTools.RouteResult(true, "보여줬습니다", days))),
			event(new AssistantMessage("정리했어요.")), event(new UserMessage("한 번 더")),
			event(routeResponse(new CoursePlanTools.RouteResult(false, "이미 짧습니다", List.of()))),
			event(new AssistantMessage("이미 짧아요.")));
		when(sessionService.getEvents("3:7")).thenReturn(events);

		List<GetAssistantMessageResponseDto> messages = new AssistantServiceImpl(mock(ChatClient.class),
			mock(TripService.class), sessionService, coursePlanTools, JsonMapper.builder().build())
			.getAssistantMessages(7L, 3L);

		assertThat(messages.get(1).coursePlan()).isSameAs(plan);
		assertThat(messages.getLast().coursePlan()).isNull();
	}

	private ToolResponseMessage routeResponse(CoursePlanTools.RouteResult result) {
		return ToolResponseMessage.builder()
			.responses(List.of(new ToolResponseMessage.ToolResponse("c1", "proposeRoute",
				JsonMapper.builder().build().writeValueAsString(result))))
			.build();
	}

	private SessionEvent event(Message message) {
		return SessionEvent.builder().sessionId("3:7").message(message).build();
	}
}
