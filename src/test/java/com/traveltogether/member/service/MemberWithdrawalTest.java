package com.traveltogether.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.Filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto.SplitRequestDto;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.request.ReissueTokenRequestDto;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.enums.TripRole;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;

/** 회원 탈퇴 테스트. 로컬 PostgreSQL·Redis와 .env가 필요하고, 끝나면 DB 변경은 되돌리거나 지운다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
@Transactional
class MemberWithdrawalTest {

	private static final String PASSWORD = "password1!";

	@Autowired
	private MemberWithdrawalService memberWithdrawalService;
	@Autowired
	private MemberService memberService;
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private JwtProvider jwtProvider;
	@Autowired
	private WebApplicationContext context;
	@Autowired
	private JdbcTemplate jdbcTemplate;
	@PersistenceContext
	private EntityManager entityManager;
	private MockMvc mockMvc;
	@Autowired
	private TripService tripService;
	@Autowired
	private TripMemberService tripMemberService;
	@Autowired
	private TripRepository tripRepository;
	@Autowired
	private ExpenseService expenseService;
	@Autowired
	private SettlementService settlementService;

	private final String guestEmail = "withdraw-" + UUID.randomUUID() + "@test.com";
	private Long host;
	private Long guest;
	private Long tripId;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
		host = signUp("withdraw-" + UUID.randomUUID() + "@test.com", "방장");
		guest = signUp(guestEmail, "게스트");
		tripId = tripService.createTrip(new CreateTripRequestDto("탈퇴 테스트", 1), host);
		String code = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		tripMemberService.createTripMember(guest, new JoinTripRequestDto(code));
	}

	/** 개인정보를 지우고 여행에서 나가며, 같은 이메일로 다시 가입할 수 있다 */
	@Test
	void deleteMemberTest() {
		String refreshToken = memberService.login(new LoginMemberRequestDto(guestEmail, PASSWORD)).refreshToken();

		memberWithdrawalService.deleteMember(guest);

		Member member = memberService.getMember(guest);
		assertThat(member.isWithdrawn()).isTrue();
		assertThat(member.getEmail()).isNull();
		assertThat(member.getPassword()).isNull();
		assertThat(member.getNickname()).isEqualTo("탈퇴한 회원");
		assertThat(tripMemberService.getActiveTripMembers(tripId)).hasSize(1);
		assertThatThrownBy(() -> memberService.reissueToken(new ReissueTokenRequestDto(refreshToken)))
			.isInstanceOf(CustomException.class);
		assertThat(signUp(guestEmail, "다시 온 사람")).isNotEqualTo(guest);
	}

	/** 방장이 탈퇴하면 남은 멤버가 방장이 된다 */
	@Test
	void deleteHostMemberTest() {
		memberWithdrawalService.deleteMember(host);
		tripRepository.flush();

		assertThat(tripMemberService.getActiveTripMembers(tripId))
			.singleElement()
			.satisfies(tripMember -> {
				assertThat(tripMember.getMember().getId()).isEqualTo(guest);
				assertThat(tripMember.getRole()).isEqualTo(TripRole.HOST);
			});
	}

	/** 혼자인 여행의 방장이 탈퇴하면 그 여행을 삭제한다 */
	@Test
	void deleteOnlyHostMemberTest() {
		Long soloTripId = tripService.createTrip(new CreateTripRequestDto("혼자 여행", 1), guest);

		// 실제 요청처럼, 만들 때의 캐시 없이 DB에서 다시 읽게 한다
		entityManager.flush();
		entityManager.clear();

		memberWithdrawalService.deleteMember(guest);
		entityManager.flush();

		assertThat(tripRepository.findById(soloTripId)).isEmpty();
		assertThat(tripRepository.findById(tripId)).isPresent();
	}

	/** 커밋까지 해도(채팅 안내·세션 정리 리스너 포함) 방장 넘기기와 여행 삭제가 성공한다 */
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void deleteMemberCommitTest() {
		Long soloTripId = tripService.createTrip(new CreateTripRequestDto("혼자 여행", 1), host);
		try {
			memberWithdrawalService.deleteMember(host);

			assertThat(tripRepository.findById(soloTripId)).isEmpty();
			assertThat(tripMemberService.getActiveTripMember(tripId, guest).getRole()).isEqualTo(TripRole.HOST);
			assertThat(memberService.getMember(host).isWithdrawn()).isTrue();
		} finally {
			// 되돌려지지 않으므로 직접 지운다
			jdbcTemplate.update("DELETE FROM trip WHERE trip_id IN (?, ?)", tripId, soloTripId);
			jdbcTemplate.update("DELETE FROM member WHERE member_id IN (?, ?)", host, guest);
		}
	}

	/** 정산이 남아 있어도 탈퇴할 수 있고, 남은 멤버의 정산 내역은 그대로 조회된다 */
	@Test
	void deleteUnsettledMemberTest() {
		expenseService.createExpense(host, tripId, new CreateExpenseRequestDto("저녁", BigDecimal.valueOf(20000),
			LocalDate.now(), null, List.of(new SplitRequestDto(host, BigDecimal.valueOf(10000)),
			new SplitRequestDto(guest, BigDecimal.valueOf(10000)))));

		memberWithdrawalService.deleteMember(guest);

		assertThat(settlementService.getSettlements(host, tripId)).hasSize(1);
	}

	/** 이메일이 없는 카카오 회원도 탈퇴 전에 받은 액세스 토큰을 더 쓸 수 없다 */
	@Test
	void deleteKakaoMemberAccessTokenTest() throws Exception {
		Member member = memberRepository.save(Member.builder()
			.kakaoId(ThreadLocalRandom.current().nextLong(Long.MAX_VALUE / 2, Long.MAX_VALUE))
			.nickname("카카오")
			.build());
		String token = "Bearer " + jwtProvider.createAccessToken(member.getId(), null);
		mockMvc.perform(get("/api/v1/members/me").header("Authorization", token)).andExpect(status().isOk());

		mockMvc.perform(delete("/api/v1/members/me").header("Authorization", token)).andExpect(status().isOk());

		mockMvc.perform(get("/api/v1/members/me").header("Authorization", token))
			.andExpect(status().isUnauthorized());
	}

	private Long signUp(String email, String nickname) {
		return memberService.signUp(new CreateMemberRequestDto(email, PASSWORD, nickname));
	}
}
