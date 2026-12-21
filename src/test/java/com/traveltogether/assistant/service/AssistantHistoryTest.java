package com.traveltogether.assistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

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

	private SessionEvent event(Message message) {
		return SessionEvent.builder().sessionId("3:7").message(message).build();
	}
}
