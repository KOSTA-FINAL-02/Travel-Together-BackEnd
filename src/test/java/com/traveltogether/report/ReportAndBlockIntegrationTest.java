package com.traveltogether.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.Filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.member.service.MemberWithdrawalService;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;

/** 신고·차단 API 테스트. 요청 본문은 앱이 보내는 그대로다. 로컬 PostgreSQL·Redis와 .env가 필요하고, 끝나면 DB 변경을 되돌린다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
@Transactional
class ReportAndBlockIntegrationTest {

	private static final String BLOCKS = "/api/v1/members/me/blocks";

	@Autowired
	private WebApplicationContext context;
	@Autowired
	private JwtProvider jwtProvider;
	@Autowired
	private JdbcTemplate jdbcTemplate;
	@Autowired
	private MemberService memberService;
	@Autowired
	private MemberWithdrawalService memberWithdrawalService;
	@Autowired
	private TripService tripService;
	@Autowired
	private TripMemberService tripMemberService;
	@Autowired
	private TripRepository tripRepository;
	@PersistenceContext
	private EntityManager entityManager;

	private MockMvc mockMvc;
	private Long me;
	private Long friend;
	private Long outsider;
	private Long tripId;
	private Long messageId;
	private Long reviewId;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context)
			.addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
		me = signUp("나");
		friend = signUp("친구");
		outsider = signUp("외부인");
		tripId = tripService.createTrip(new CreateTripRequestDto("신고 테스트", 1), friend);
		String code = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		tripMemberService.createTripMember(me, new JoinTripRequestDto(code));
		entityManager.flush();

		messageId = insertMessage(friend, "TEXT", "나쁜 말");
		Long placeId = jdbcTemplate.queryForObject("""
			INSERT INTO place (category_id, source, source_id, place_name, address, x, y)
			VALUES ((SELECT min(category_id) FROM category), 'TOUR', ?, '신고 테스트 장소', '주소', 126.9, 33.4)
			RETURNING place_id""", Long.class, "t" + UUID.randomUUID().toString().substring(0, 12));
		reviewId = jdbcTemplate.queryForObject(
			"INSERT INTO review (place_id, member_id, content) VALUES (?, ?, '나쁜 후기') RETURNING review_id",
			Long.class, placeId, friend);
	}

	/** 후기를 신고하면 그때의 내용과 작성자를 남기고, 다시 신고하면 409 */
	@Test
	void reportReviewTest() throws Exception {
		String body = """
			{"target_type":"REVIEW","target_id":%d,"reason":"ABUSE","detail":" 욕설이 있어요 "}""".formatted(reviewId);

		report(me, body).andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value(20100))
			.andExpect(jsonPath("$.data").isNumber());

		Map<String, Object> report = findReports().getFirst();
		assertThat(report).containsEntry("reported_member_id", friend).containsEntry("target_id", reviewId)
			.containsEntry("target_type", "REVIEW").containsEntry("content", "나쁜 후기")
			.containsEntry("reason", "ABUSE").containsEntry("detail", "욕설이 있어요").containsEntry("handled_at", null);
		report(me, body).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40908));
	}

	/** 채팅은 그 여행의 멤버만 신고할 수 있다 */
	@Test
	void reportMessageTest() throws Exception {
		String body = """
			{"target_type":"MESSAGE","target_id":%d,"reason":"SPAM"}""".formatted(messageId);

		report(outsider, body).andExpect(status().isForbidden());
		report(me, body).andExpect(status().isCreated());

		assertThat(findReports()).singleElement().satisfies(report -> assertThat(report)
			.containsEntry("content", "나쁜 말").containsEntry("reported_member_id", friend)
			.containsEntry("detail", null));
	}

	/** AI 비서의 답은 내용을 받아 남기고, 여러 번 신고할 수 있다 */
	@Test
	void reportAssistantMessageTest() throws Exception {
		String body = """
			{"target_type":"ASSISTANT_MESSAGE","trip_id":%d,"content":"틀린 답","reason":"FALSE_INFO"}"""
			.formatted(tripId);

		report(outsider, body).andExpect(status().isForbidden());
		report(me, body).andExpect(status().isCreated());
		report(me, body).andExpect(status().isCreated());

		assertThat(findReports()).hasSize(2).allSatisfy(report -> assertThat(report)
			.containsEntry("content", "틀린 답").containsEntry("reported_member_id", null)
			.containsEntry("target_id", null));
	}

	/** 내 글, SYSTEM 메시지, 빠진 값은 400, 없는 글은 404, 로그인하지 않았으면 401 */
	@Test
	void reportInvalidTest() throws Exception {
		Long systemMessageId = insertMessage(null, "SYSTEM", "친구님이 들어왔습니다.");

		report(friend, "{\"target_type\":\"REVIEW\",\"target_id\":" + reviewId + ",\"reason\":\"ETC\"}")
			.andExpect(status().isBadRequest());
		report(me, "{\"target_type\":\"MESSAGE\",\"target_id\":" + systemMessageId + ",\"reason\":\"ETC\"}")
			.andExpect(status().isBadRequest());
		report(me, "{\"target_type\":\"REVIEW\",\"reason\":\"ETC\"}").andExpect(status().isBadRequest());
		report(me, "{\"target_type\":\"REVIEW\",\"target_id\":" + reviewId + "}").andExpect(status().isBadRequest());
		report(me, "{\"target_type\":\"ASSISTANT_MESSAGE\",\"trip_id\":" + tripId + ",\"reason\":\"ETC\"}")
			.andExpect(status().isBadRequest());
		report(me, "{\"target_type\":\"MESSAGE\",\"target_id\":9000000000,\"reason\":\"ETC\"}")
			.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value(40414));
		report(me, "{\"target_type\":\"REVIEW\",\"target_id\":9000000000,\"reason\":\"ETC\"}")
			.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());
		assertThat(findReports()).isEmpty();
	}

	/** 차단·목록·해제. 같은 요청을 다시 보내도 성공하고, 차단당한 쪽의 목록에는 나오지 않는다 */
	@Test
	void blockTest() throws Exception {
		block(me, friend).andExpect(status().isCreated()).andExpect(jsonPath("$.data").isEmpty());
		block(me, friend).andExpect(status().isCreated());
		block(me, outsider).andExpect(status().isCreated());

		getBlocks(me).andExpect(status().isOk())
			.andExpect(jsonPath("$.data.length()").value(2))
			.andExpect(jsonPath("$.data[0].member_id").value(outsider))
			.andExpect(jsonPath("$.data[1].member_id").value(friend))
			.andExpect(jsonPath("$.data[1].nickname").value("친구"))
			.andExpect(jsonPath("$.data[1].created_at").isNotEmpty());
		getBlocks(friend).andExpect(jsonPath("$.data.length()").value(0));

		unblock(me, friend).andExpect(status().isOk());
		unblock(me, friend).andExpect(status().isOk());
		getBlocks(me).andExpect(jsonPath("$.data.length()").value(1));
	}

	/** 나 자신은 400, 없는 회원은 404 */
	@Test
	void blockInvalidTest() throws Exception {
		block(me, me).andExpect(status().isBadRequest());
		block(me, 9_000_000_000L).andExpect(status().isNotFound());
		mockMvc.perform(post(BLOCKS).header("Authorization", token(me)).contentType(MediaType.APPLICATION_JSON)
			.content("{}")).andExpect(status().isBadRequest());
	}

	/** 탈퇴하면 내가 한 차단만 지운다 */
	@Test
	void withdrawTest() throws Exception {
		block(me, friend);
		block(outsider, me);

		memberWithdrawalService.deleteMember(me);
		entityManager.flush();

		assertThat(countBlocks(me)).isZero();
		assertThat(countBlocks(outsider)).isEqualTo(1);
	}

	private ResultActions report(Long memberId, String body) throws Exception {
		return mockMvc.perform(post("/api/v1/reports").header("Authorization", token(memberId))
			.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions block(Long memberId, Long target) throws Exception {
		return mockMvc.perform(post(BLOCKS).header("Authorization", token(memberId))
			.contentType(MediaType.APPLICATION_JSON).content("{\"member_id\":" + target + "}"));
	}

	private ResultActions unblock(Long memberId, Long target) throws Exception {
		return mockMvc.perform(delete(BLOCKS + "/" + target).header("Authorization", token(memberId)));
	}

	private ResultActions getBlocks(Long memberId) throws Exception {
		return mockMvc.perform(get(BLOCKS).header("Authorization", token(memberId)));
	}

	private List<Map<String, Object>> findReports() {
		return jdbcTemplate.queryForList("SELECT * FROM report WHERE member_id IN (?, ?, ?)", me, friend, outsider);
	}

	private int countBlocks(Long memberId) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM member_block WHERE member_id = ?", Integer.class,
			memberId);
	}

	private Long insertMessage(Long memberId, String type, String content) {
		return jdbcTemplate.queryForObject("""
			INSERT INTO message (trip_id, member_id, message_type, content) VALUES (?, ?, ?, ?)
			RETURNING message_id""", Long.class, tripId, memberId, type, content);
	}

	private String token(Long memberId) {
		return "Bearer " + jwtProvider.createAccessToken(memberId, memberService.getMember(memberId).getEmail());
	}

	private Long signUp(String nickname) {
		return memberService.signUp(
			new CreateMemberRequestDto("report-" + UUID.randomUUID() + "@test.com", "password1!", nickname));
	}
}
