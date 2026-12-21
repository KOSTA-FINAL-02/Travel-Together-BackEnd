package com.traveltogether.assistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.sun.net.httpserver.HttpServer;
import com.traveltogether.assistant.dto.request.CreateAssistantMessageRequestDto;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.trip.service.TripService;

/** 가짜 OpenAI 서버로 도구 호출과 대화 저장을 확인한다. 로컬 PostgreSQL과 .env가 필요하다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
class AssistantServiceTest {

	private static final List<String> REQUESTS = new CopyOnWriteArrayList<>();
	private static final HttpServer SERVER = startServer();

	@Autowired
	private AssistantService assistantService;
	@Autowired
	private JdbcTemplate jdbcTemplate;
	@MockitoBean
	private TripService tripService;
	@MockitoBean
	private CourseService courseService;

	@DynamicPropertySource
	static void openAi(DynamicPropertyRegistry registry) {
		registry.add("spring.ai.openai.base-url", () -> "http://localhost:" + SERVER.getAddress().getPort() + "/v1");
		registry.add("spring.ai.openai.api-key", () -> "test-key");
	}

	@AfterAll
	static void stopServer() {
		SERVER.stop(0);
	}

	/** 모델이 코스 조회 도구를 부르면 서버가 넣은 여행·회원 id로 실행하고, 질문과 답을 저장한다 */
	@Test
	@Transactional
	void createAssistantMessageTest() {
		var response = assistantService.createAssistantMessage(7L, 3L,
			new CreateAssistantMessageRequestDto("코스 알려줘"));

		assertThat(response.content()).isEqualTo("코스가 비어 있어요");
		verify(tripService, atLeastOnce()).validateTripMember(7L, 3L);
		verify(courseService).getCourses(3L, 7L);
		assertThat(REQUESTS).hasSize(2);
		assertThat(REQUESTS.getFirst()).contains("\"reasoning_effort\":\"none\"");
		assertThat(jdbcTemplate.queryForList(
			"SELECT message_type FROM ai_session_event WHERE session_id = '3:7' ORDER BY seq",
			String.class)).containsExactly("USER", "ASSISTANT", "TOOL", "ASSISTANT");

		// 다음 질문에는 지난 대화가 함께 전달된다
		assistantService.createAssistantMessage(7L, 3L, new CreateAssistantMessageRequestDto("다시 알려줘"));
		assertThat(REQUESTS.getLast()).contains("코스 알려줘", "다시 알려줘");

		// 답을 기다리는 사이에 여행에서 나갔으면 거부하고 대화를 남기지 않는다
		doNothing().doThrow(new CustomException(ErrorCode.FORBIDDEN)).when(tripService).validateTripMember(7L, 3L);
		assertThatThrownBy(() -> assistantService.createAssistantMessage(7L, 3L,
			new CreateAssistantMessageRequestDto("또 알려줘"))).isInstanceOf(CustomException.class);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM ai_session WHERE id = '3:7'", Integer.class))
			.isZero();
	}

	/** 첫 요청에는 도구 호출을, 다음 요청에는 최종 답을 돌려준다 */
	private static HttpServer startServer() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.createContext("/", exchange -> {
				REQUESTS.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
				String message = REQUESTS.size() == 1
					? """
					{"role":"assistant","content":null,"tool_calls":[{"id":"call_1","type":"function",
					"function":{"name":"getCourses","arguments":"{}"}}]}"""
					: """
					{"role":"assistant","content":"코스가 비어 있어요"}""";
				String finish = REQUESTS.size() == 1 ? "tool_calls" : "stop";
				byte[] body = """
					{"id":"c","object":"chat.completion","created":0,"model":"test",
					"choices":[{"index":0,"message":%s,"finish_reason":"%s","logprobs":null}]}"""
					.formatted(message, finish).getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, body.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(body);
				}
			});
			server.start();
			return server;
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
