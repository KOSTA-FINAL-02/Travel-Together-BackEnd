package com.traveltogether.assistant.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.traveltogether.assistant.tool.CoursePlanTools;
import com.traveltogether.assistant.tool.PlaceTools;
import com.traveltogether.assistant.tool.TripTools;

/** AI 비서가 쓰는 ChatClient. 페르소나, 대화 기억, 도구를 여기서 붙인다 */
@Configuration
@EnableScheduling
public class AssistantConfig {

	/** 모델에 다시 보내는 지난 기록 수. 대화가 길어져도 비용이 계속 늘지 않게 자른다 */
	private static final int HISTORY_SIZE = 20;

	@Bean
	public ChatClient assistantChatClient(ChatClient.Builder builder, SessionService sessionService,
		TripTools tripTools, PlaceTools placeTools, CoursePlanTools coursePlanTools,
		@Value("classpath:prompts/assistant-system.st") Resource systemPrompt) {

		return builder
			.defaultSystem(systemPrompt)
			.defaultAdvisors(SessionMemoryAdvisor.builder(sessionService)
				.eventFilter(EventFilter.lastN(HISTORY_SIZE))
				.build())
			.defaultTools(tripTools, placeTools, coursePlanTools)
			.build();
	}
}
