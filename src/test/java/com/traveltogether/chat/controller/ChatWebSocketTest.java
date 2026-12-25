package com.traveltogether.chat.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;
import com.traveltogether.vote.dto.request.CreateVoteRequestDto;
import com.traveltogether.vote.enums.VoteType;
import com.traveltogether.vote.service.VoteService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 채팅 웹소켓 통합 테스트. 로컬 PostgreSQL과 .env가 필요하다.
 * 방장·게스트·외부인 회원과 여행을 만들고, 끝나면 만든 여행과 회원을 지운다(메시지·멤버는 여행과 함께 지워진다)
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
	properties = "ingest.auto-collect.enabled=false")
class ChatWebSocketTest {

	private static final String PASSWORD = "password1234";
	/** 구독(SUBSCRIBE)은 비동기로 처리돼, 보내기 전에 서버에 등록될 시간을 준다 */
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
	private VoteService voteService;

	@Autowired
	private TripRepository tripRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private SimpUserRegistry userRegistry;

	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private final List<Long> memberIds = new ArrayList<>();
	private final List<String> emails = new ArrayList<>();
	private final List<StompSession> sessions = new ArrayList<>();
	private WebSocketStompClient stompClient;
	private Long tripId;
	private Long hostId;
	private Long guestId;
	private String hostToken;
	private String guestToken;
	private String outsiderToken;

	@BeforeEach
	void setUp() {
		stompClient = new WebSocketStompClient(new StandardWebSocketClient());
		stompClient.setMessageConverter(new JacksonJsonMessageConverter());

		hostId = signUp("방장");
		guestId = signUp("게스트");
		signUp("외부인");
		hostToken = login(0);
		guestToken = login(1);
		outsiderToken = login(2);

		tripId = tripService.createTrip(new CreateTripRequestDto("채팅 테스트", 1), hostId);
		String invitationCode = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		tripMemberService.createTripMember(guestId, new JoinTripRequestDto(invitationCode));
	}

	@AfterEach
	void tearDown() {
		sessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
		if (tripId != null) {
			// 예전에 만든 DB는 투표 항목이 여행과 함께 지워지지 않아 먼저 지운다
			jdbcTemplate.update("""
				DELETE FROM vote_option WHERE vote_id IN (SELECT v.vote_id FROM vote v
				JOIN trip_member tm ON tm.trip_member_id = v.trip_member_id WHERE tm.trip_id = ?)""", tripId);
			jdbcTemplate.update("DELETE FROM trip WHERE trip_id = ?", tripId);
		}
		memberIds.forEach(id -> jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", id));
	}

	/** 게스트가 보낸 메시지가 방장과 게스트 모두에게 가고, 이전 메시지 조회에도 나온다 */
	@Test
	void createMessageTest() throws Exception {
		StompSession host = connect(hostToken, new ErrorFrames());
		StompSession guest = connect(guestToken, new ErrorFrames());
		BlockingQueue<JsonNode> hostReceived = subscribe(host, topic());
		BlockingQueue<JsonNode> guestReceived = subscribe(guest, topic());
		Thread.sleep(SUBSCRIBE_WAIT_MS);

		guest.send("/app/trips/" + tripId + "/messages", Map.of("content", "안녕하세요"));

		for (BlockingQueue<JsonNode> received : List.of(hostReceived, guestReceived)) {
			JsonNode message = received.poll(5, TimeUnit.SECONDS);
			assertThat(message).isNotNull();
			assertThat(message.get("content").asString()).isEqualTo("안녕하세요");
			assertThat(message.get("member_id").asLong()).isEqualTo(guestId);
			assertThat(message.get("nickname").asString()).isEqualTo("게스트");
			assertThat(message.get("message_type").asString()).isEqualTo("TEXT");
		}

		JsonNode response = get("/api/v1/trips/" + tripId + "/messages", hostToken);
		assertThat(response.get("code").asInt()).isEqualTo(20000);
		assertThat(response.get("data")).extracting(node -> node.get("content").asString())
			.containsExactly("게스트님이 참여했습니다.", "안녕하세요");
	}

	/** 빈 메시지는 보낸 사람의 채팅 에러 큐로만 INVALID_INPUT이 가고, 공통 알림 큐와 여행방에는 전달되지 않는다 */
	@Test
	void createMessageInvalidTest() throws Exception {
		StompSession guest = connect(guestToken, new ErrorFrames());
		BlockingQueue<JsonNode> errors = subscribe(guest, "/user/queue/chat-errors");
		BlockingQueue<JsonNode> notices = subscribe(guest, "/user/queue/errors");
		BlockingQueue<JsonNode> received = subscribe(guest, topic());
		Thread.sleep(SUBSCRIBE_WAIT_MS);

		guest.send("/app/trips/" + tripId + "/messages", Map.of("content", "  "));

		JsonNode error = errors.poll(5, TimeUnit.SECONDS);
		assertThat(error).isNotNull();
		assertThat(error.get("code").asInt()).isEqualTo(40000);
		assertThat(error.get("message").asString()).isEqualTo("메시지를 입력해 주세요.");
		assertThat(received.poll(1, TimeUnit.SECONDS)).isNull();
		assertThat(notices.poll(1, TimeUnit.SECONDS)).isNull();
	}

	/** 여행 멤버가 아니면 여행방을 구독할 수 없다. 연결은 유지되고 그 연결의 공통 알림 큐로 거절 이유가 온다 */
	@Test
	void subscribeNotMemberTest() throws Exception {
		ErrorFrames errorFrames = new ErrorFrames();
		StompSession outsider = connect(outsiderToken, errorFrames);
		BlockingQueue<JsonNode> notices = subscribe(outsider, "/user/queue/errors");
		Thread.sleep(SUBSCRIBE_WAIT_MS);
		subscribe(outsider, topic());

		JsonNode notice = notices.poll(5, TimeUnit.SECONDS);
		assertThat(notice).as("구독 거절 알림").isNotNull();
		assertThat(notice.get("code").asInt()).isEqualTo(40300);
		assertThat(notice.get("message").asString()).isEqualTo("권한이 없습니다.");
		assertThat(notice.get("data").get("trip_id").asLong()).isEqualTo(tripId);
		assertThat(notice.get("data").get("destination").asString()).isEqualTo(topic());
		errorFrames.assertNone();
		assertThat(outsider.isConnected()).isTrue();
	}

	/** 다른 여행방을 한꺼번에 듣는 와일드카드 구독은 막는다. 여행방 주소가 아니라 trip_id는 null이고, 연결은 유지된다 */
	@Test
	void subscribeWildcardTest() throws Exception {
		ErrorFrames errorFrames = new ErrorFrames();
		StompSession guest = connect(guestToken, errorFrames);
		BlockingQueue<JsonNode> notices = subscribe(guest, "/user/queue/errors");
		Thread.sleep(SUBSCRIBE_WAIT_MS);
		subscribe(guest, "/topic/trips/**");

		JsonNode notice = notices.poll(5, TimeUnit.SECONDS);
		assertThat(notice).as("구독 거절 알림").isNotNull();
		assertThat(notice.get("code").asInt()).isEqualTo(40300);
		assertThat(notice.get("data").get("trip_id").isNull()).isTrue();
		assertThat(notice.get("data").get("destination").asString()).isEqualTo("/topic/trips/**");
		errorFrames.assertNone();
		assertThat(guest.isConnected()).isTrue();
	}

	/** 잘못된 토큰으로는 연결할 수 없다 */
	@Test
	void connectInvalidTokenTest() throws Exception {
		ErrorFrames errorFrames = new ErrorFrames();
		StompHeaders connectHeaders = new StompHeaders();
		connectHeaders.add("Authorization", "Bearer wrong-token");
		stompClient.connectAsync(url(), new WebSocketHttpHeaders(), connectHeaders, errorFrames);

		StompHeaders error = errorFrames.poll();
		assertThat(error.getFirst("message")).isEqualTo("로그인이 필요합니다.");
		assertThat(error.getFirst("code")).isEqualTo("40101");
	}

	/** /topic으로 바로 보내면 브로커가 퍼뜨리지 않고 거절한다 */
	@Test
	void sendToTopicTest() throws Exception {
		StompSession host = connect(hostToken, new ErrorFrames());
		BlockingQueue<JsonNode> hostReceived = subscribe(host, topic());
		ErrorFrames guestErrors = new ErrorFrames();
		StompSession guest = connect(guestToken, guestErrors);
		Thread.sleep(SUBSCRIBE_WAIT_MS);

		guest.send(topic(), Map.of("content", "가짜 메시지"));

		assertThat(guestErrors.poll().getFirst("code")).isEqualTo("40300");
		assertThat(hostReceived.poll(1, TimeUnit.SECONDS)).isNull();
	}

	/** 다른 회원이 참여하면 채팅방을 보고 있던 방장에게 SYSTEM 메시지가 가고, 이전 메시지 조회에도 나온다 */
	@Test
	void joinMessageTest() throws Exception {
		StompSession host = connect(hostToken, new ErrorFrames());
		BlockingQueue<JsonNode> hostReceived = subscribe(host, topic());
		Thread.sleep(SUBSCRIBE_WAIT_MS);

		String invitationCode = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		tripMemberService.createTripMember(memberIds.get(2), new JoinTripRequestDto(invitationCode));

		JsonNode joinMessage = hostReceived.poll(5, TimeUnit.SECONDS);
		assertThat(joinMessage).isNotNull();
		assertThat(joinMessage.get("message_type").asString()).isEqualTo("SYSTEM");
		assertThat(joinMessage.get("content").asString()).isEqualTo("외부인님이 참여했습니다.");
		assertThat(joinMessage.get("member_id").isNull()).isTrue();
		JsonNode messages = get("/api/v1/trips/" + tripId + "/messages", outsiderToken).get("data");
		assertThat(messages.get(messages.size() - 1).get("content").asString()).isEqualTo("외부인님이 참여했습니다.");
	}

	/** 투표를 만들면 채팅방을 보고 있던 멤버에게 VOTE 메시지가 가고, 이전 메시지 조회에도 나온다 */
	@Test
	void voteMessageTest() throws Exception {
		StompSession host = connect(hostToken, new ErrorFrames());
		BlockingQueue<JsonNode> hostReceived = subscribe(host, topic());
		Thread.sleep(SUBSCRIBE_WAIT_MS);

		voteService.createVote(guestId, tripId,
			new CreateVoteRequestDto("여기 갈까?", VoteType.PROS_CONS, "설명", null, null, false, null));

		JsonNode received = hostReceived.poll(5, TimeUnit.SECONDS);
		assertThat(received).isNotNull();
		JsonNode messages = get("/api/v1/trips/" + tripId + "/messages", hostToken).get("data");
		for (JsonNode message : List.of(received, messages.get(messages.size() - 1))) {
			assertThat(message.get("message_type").asString()).isEqualTo("VOTE");
			assertThat(message.get("content").asString()).isEqualTo("여기 갈까?");
			assertThat(message.get("member_id").asLong()).isEqualTo(guestId);
			assertThat(message.get("nickname").asString()).isEqualTo("게스트");
		}
	}

	/** 구독 중에 강퇴되면 방장에게 SYSTEM 메시지가, 본인에게 40304가 가고, 그 뒤 여행방 메시지는 방장에게만 간다 */
	@Test
	void deleteSubscriptionsTest() throws Exception {
		StompSession host = connect(hostToken, new ErrorFrames());
		StompSession guest = connect(guestToken, new ErrorFrames());
		BlockingQueue<JsonNode> hostReceived = subscribe(host, topic());
		BlockingQueue<JsonNode> guestReceived = subscribe(guest, topic());
		BlockingQueue<JsonNode> guestErrors = subscribe(guest, "/user/queue/errors");
		Thread.sleep(SUBSCRIBE_WAIT_MS);

		tripMemberService.deleteTripMemberByHost(hostId, guestId, tripId);

		JsonNode leaveMessage = hostReceived.poll(5, TimeUnit.SECONDS);
		assertThat(leaveMessage).isNotNull();
		assertThat(leaveMessage.get("message_type").asString()).isEqualTo("SYSTEM");
		assertThat(leaveMessage.get("content").asString()).endsWith("님이 나갔습니다.");
		JsonNode notice = guestErrors.poll(5, TimeUnit.SECONDS);
		assertThat(notice).isNotNull();
		assertThat(notice.get("code").asInt()).isEqualTo(40304);
		assertThat(notice.get("data").get("trip_id").asLong()).isEqualTo(tripId);
		// 나간 메시지 전송과 구독 해제는 둘 다 커밋 뒤라 순서가 정해져 있지 않아, 강퇴된 본인이 나간 메시지를 받았을 수도 있다.
		guestReceived.clear();

		host.send("/app/trips/" + tripId + "/messages", Map.of("content", "강퇴 뒤 메시지"));

		JsonNode message = hostReceived.poll(5, TimeUnit.SECONDS);
		assertThat(message).isNotNull();
		assertThat(message.get("content").asString()).isEqualTo("강퇴 뒤 메시지");
		assertThat(guestReceived.poll(1, TimeUnit.SECONDS)).isNull();
		assertThat(guest.isConnected()).isTrue();
	}

	/** 여행 삭제도 멤버마다 나가기 이벤트를 발행한다. 나간 메시지를 남길 여행이 없어도 삭제는 성공한다 */
	@Test
	void deleteTripTest() {
		tripService.deleteTrip(hostId, tripId);

		assertThat(tripRepository.findById(tripId)).isEmpty();
	}

	/**
	 * 강퇴 해제는 회원의 연결 id를 SimpUserRegistry에서 가져온다. 연결은 CONNECTED 응답 전에 기록되므로,
	 * 클라이언트가 CONNECTED를 받은 시점(구독을 보낼 수 있게 된 시점)에는 이미 그 회원의 연결이 있어야 한다
	 */
	@Test
	void connectRegistersSessionTest() throws Exception {
		connect(guestToken, new ErrorFrames());

		assertThat(userRegistry.getUser(String.valueOf(guestId))).isNotNull()
			.satisfies(user -> assertThat(user.getSessions()).hasSize(1));
	}

	/** 이전 메시지를 size개씩 오래된→최신 순으로 주고, before_id로 그 이전을 이어서 준다 */
	@Test
	void getMessagesCursorTest() throws Exception {
		StompSession guest = connect(guestToken, new ErrorFrames());
		BlockingQueue<JsonNode> received = subscribe(guest, topic());
		Thread.sleep(SUBSCRIBE_WAIT_MS);
		for (String content : List.of("하나", "둘", "셋")) {
			guest.send("/app/trips/" + tripId + "/messages", Map.of("content", content));
			assertThat(received.poll(5, TimeUnit.SECONDS)).isNotNull();
		}

		JsonNode latest = get("/api/v1/trips/" + tripId + "/messages?size=2", guestToken).get("data");
		assertThat(latest).extracting(node -> node.get("content").asString()).containsExactly("둘", "셋");

		long beforeId = latest.get(0).get("message_id").asLong();
		JsonNode older = get("/api/v1/trips/" + tripId + "/messages?size=2&before_id=" + beforeId, guestToken)
			.get("data");
		assertThat(older).extracting(node -> node.get("content").asString())
			.containsExactly("게스트님이 참여했습니다.", "하나");

		JsonNode forbidden = get("/api/v1/trips/" + tripId + "/messages", outsiderToken);
		assertThat(forbidden.get("code").asInt()).isEqualTo(40300);
	}

	private Long signUp(String nickname) {
		String email = "chat-" + UUID.randomUUID() + "@test.com";
		Long id = memberService.signUp(new CreateMemberRequestDto(email, PASSWORD, nickname));
		memberIds.add(id);
		emails.add(email);
		return id;
	}

	private String login(int index) {
		return memberService.login(new LoginMemberRequestDto(emails.get(index), PASSWORD)).accessToken();
	}

	private String url() {
		return "ws://localhost:" + port + "/ws";
	}

	private String topic() {
		return "/topic/trips/" + tripId + "/messages";
	}

	private StompSession connect(String token, ErrorFrames handler) throws Exception {
		StompHeaders connectHeaders = new StompHeaders();
		connectHeaders.add("Authorization", "Bearer " + token);
		StompSession session = stompClient.connectAsync(url(), new WebSocketHttpHeaders(), connectHeaders, handler)
			.get(5, TimeUnit.SECONDS);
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

	private JsonNode get(String path, String token) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
			.header("Authorization", "Bearer " + token)
			.GET()
			.build();
		HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
		return jsonMapper.readTree(response.body());
	}

	/** 서버가 보낸 ERROR 프레임의 헤더를 모은다 */
	private static class ErrorFrames extends StompSessionHandlerAdapter {

		private final BlockingQueue<StompHeaders> frames = new LinkedBlockingQueue<>();

		@Override
		public void handleFrame(StompHeaders headers, Object payload) {
			frames.add(headers);
		}

		StompHeaders poll() throws InterruptedException {
			StompHeaders headers = frames.poll(5, TimeUnit.SECONDS);
			assertThat(headers).as("ERROR 프레임").isNotNull();
			return headers;
		}

		/** ERROR 프레임이 오지 않았는지(연결이 끊기지 않았는지) 확인한다 */
		void assertNone() throws InterruptedException {
			assertThat(frames.poll(1, TimeUnit.SECONDS)).as("ERROR 프레임").isNull();
		}
	}
}
