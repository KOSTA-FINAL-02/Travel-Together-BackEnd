package com.traveltogether.course.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.lang.reflect.Type;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.traveltogether.course.dto.request.CreateCoursePlacesRequestDto;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.course.service.CoursePlaceEditService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateTripRequestDto;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;

import tools.jackson.databind.JsonNode;

/**
 * 코스 실시간 반영 통합 테스트. 로컬 PostgreSQL과 .env가 필요하다.
 * 앱과 같은 방식(STOMP, /ws, CONNECT 토큰)으로 연결해 코스방(/topic/trips/{trip_id}/courses)에서 받는 메시지를 확인한다.
 * 방장·게스트·외부인 회원과 1일 여행을 만들고, 끝나면 만든 여행과 회원을 지운다(일차·장소·북마크는 여행과 함께 지워진다)
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
	properties = "ingest.auto-collect.enabled=false")
class CourseRealtimeTest {

	private static final String PASSWORD = "password1234";
	/** 구독(SUBSCRIBE)은 비동기로 처리돼, 변경 전에 서버에 등록될 시간을 준다 */
	private static final long SUBSCRIBE_WAIT_MS = 500;

	@LocalServerPort
	private int port;

	@Autowired
	private MemberService memberService;

	@Autowired
	private TripService tripService;

	@Autowired
	private TripMemberService tripMemberService;

	@Autowired
	private TripRepository tripRepository;

	@Autowired
	private CourseService courseService;

	@Autowired
	private CoursePlaceEditService coursePlaceEditService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private final List<Long> memberIds = new ArrayList<>();
	private final List<String> emails = new ArrayList<>();
	private final List<StompSession> sessions = new ArrayList<>();
	private WebSocketStompClient stompClient;
	private Long tripId;
	private Long courseId;
	private Long hostId;
	private Long guestId;

	@BeforeEach
	void setUp() {
		stompClient = new WebSocketStompClient(new StandardWebSocketClient());
		stompClient.setMessageConverter(new JacksonJsonMessageConverter());

		hostId = signUp("방장");
		guestId = signUp("게스트");
		signUp("외부인");

		tripId = tripService.createTrip(new CreateTripRequestDto("코스 실시간 테스트", 1), hostId);
		String invitationCode = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		tripMemberService.createTripMember(guestId, new JoinTripRequestDto(invitationCode));
		courseId = courseService.getCourses(tripId, hostId).getFirst().courseId();
	}

	@AfterEach
	void tearDown() {
		sessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
		if (tripId != null) {
			jdbcTemplate.update("DELETE FROM trip WHERE trip_id = ?", tripId);
		}
		memberIds.forEach(id -> jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", id));
	}

	/** 게스트가 장소를 담으면 방장의 코스방으로 그 일차 하나(조회 응답의 원소와 같은 모양)가 온다 */
	@Test
	void createCoursePlacesBroadcastTest() throws Exception {
		List<Long> placeIds = jdbcTemplate.queryForList("SELECT place_id FROM place LIMIT 1", Long.class);
		assumeFalse(placeIds.isEmpty(), "장소 데이터가 없으면 건너뛴다");
		BlockingQueue<JsonNode> received = subscribe(connect(token(0)), topic());
		Thread.sleep(SUBSCRIBE_WAIT_MS);

		coursePlaceEditService.createCoursePlaces(tripId, courseId, guestId,
			new CreateCoursePlacesRequestDto(placeIds));

		JsonNode course = received.poll(5, TimeUnit.SECONDS);
		assertThat(course).as("코스 변경 메시지").isNotNull();
		assertThat(course.get("course_id").asLong()).isEqualTo(courseId);
		assertThat(course.get("day").asInt()).isEqualTo(1);
		assertThat(course.get("version").asLong()).isEqualTo(1L);
		assertThat(course.get("places")).hasSize(1);
		assertThat(course.get("places").get(0).get("section").asString()).isEqualTo("DINNER");
		assertThat(course.get("places").get(0).get("place").get("place_id").asLong()).isEqualTo(placeIds.getFirst());
	}

	/** 방장이 여행 날짜를 정하면 날짜가 바뀐 일차가 온다. date는 앱이 읽는 "yyyy-MM-dd" 문자열이다 */
	@Test
	void updateTripDatesBroadcastTest() throws Exception {
		BlockingQueue<JsonNode> received = subscribe(connect(token(1)), topic());
		Thread.sleep(SUBSCRIBE_WAIT_MS);
		LocalDate startDate = LocalDate.of(2027, 1, 10);

		tripService.updateTrip(hostId, tripId, new UpdateTripRequestDto(null, startDate, startDate, null));

		JsonNode course = received.poll(5, TimeUnit.SECONDS);
		assertThat(course).as("코스 변경 메시지").isNotNull();
		assertThat(course.get("course_id").asLong()).isEqualTo(courseId);
		assertThat(course.get("date").isString()).isTrue();
		assertThat(course.get("date").asString()).isEqualTo("2027-01-10");
		assertThat(course.get("version").asLong()).isEqualTo(1L);
	}

	/** 실패해 롤백된 변경(없는 코스 장소 삭제)은 보내지 않는다 */
	@Test
	void rollbackNoBroadcastTest() throws Exception {
		BlockingQueue<JsonNode> received = subscribe(connect(token(0)), topic());
		Thread.sleep(SUBSCRIBE_WAIT_MS);

		assertThatThrownBy(() -> coursePlaceEditService.deleteCoursePlace(tripId, courseId, Long.MAX_VALUE, guestId))
			.isInstanceOf(CustomException.class);

		assertThat(received.poll(1, TimeUnit.SECONDS)).isNull();
	}

	/** 여행 구성원이 아니면 코스방 구독이 거절되고, 연결은 유지된 채 공통 알림 큐로 거절된 주소가 온다 */
	@Test
	void subscribeNotMemberTest() throws Exception {
		StompSession outsider = connect(token(2));
		BlockingQueue<JsonNode> notices = subscribe(outsider, "/user/queue/errors");
		Thread.sleep(SUBSCRIBE_WAIT_MS);
		subscribe(outsider, topic());

		JsonNode notice = notices.poll(5, TimeUnit.SECONDS);
		assertThat(notice).as("구독 거절 알림").isNotNull();
		assertThat(notice.get("code").asInt()).isEqualTo(40300);
		assertThat(notice.get("data").get("trip_id").asLong()).isEqualTo(tripId);
		assertThat(notice.get("data").get("destination").asString()).isEqualTo(topic());
		assertThat(outsider.isConnected()).isTrue();
	}

	private Long signUp(String nickname) {
		String email = "course-" + UUID.randomUUID() + "@test.com";
		Long id = memberService.signUp(new CreateMemberRequestDto(email, PASSWORD, nickname));
		memberIds.add(id);
		emails.add(email);
		return id;
	}

	/** 0: 방장, 1: 게스트, 2: 외부인 */
	private String token(int index) {
		return memberService.login(new LoginMemberRequestDto(emails.get(index), PASSWORD)).accessToken();
	}

	private String topic() {
		return "/topic/trips/" + tripId + "/courses";
	}

	private StompSession connect(String token) throws Exception {
		StompHeaders connectHeaders = new StompHeaders();
		connectHeaders.add("Authorization", "Bearer " + token);
		StompSession session = stompClient.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(),
			connectHeaders, new StompSessionHandlerAdapter() {
			}).get(5, TimeUnit.SECONDS);
		sessions.add(session);
		return session;
	}

	private BlockingQueue<JsonNode> subscribe(StompSession session, String destination) {
		BlockingQueue<JsonNode> received = new LinkedBlockingQueue<>();
		session.subscribe(destination, new StompFrameHandler() {
			@Override
			public Type getPayloadType(StompHeaders headers) {
				return JsonNode.class;
			}

			@Override
			public void handleFrame(StompHeaders headers, Object payload) {
				received.add((JsonNode)payload);
			}
		});
		return received;
	}
}
