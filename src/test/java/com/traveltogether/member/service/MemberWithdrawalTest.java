package com.traveltogether.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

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
import org.springframework.transaction.support.TransactionTemplate;

import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto.SplitRequestDto;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.request.ReissueTokenRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberRequestDto;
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
	@Autowired
	private TransactionTemplate transactionTemplate;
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

	/** 참여가 확정되기 전에 시작한 탈퇴는 참여를 기다렸다가 그 여행에서도 나간다 */
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void deleteMemberWhileJoiningTest() throws Exception {
		Long joiner = signUp("withdraw-" + UUID.randomUUID() + "@test.com", "참여자");
		String code = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		try {
			overlap(() -> tripMemberService.createTripMember(joiner, new JoinTripRequestDto(code)),
				() -> memberWithdrawalService.deleteMember(joiner));

			assertThat(activeTripCount(joiner)).isZero();
		} finally {
			cleanUp(joiner);
		}
	}

	/** 탈퇴 중에 들어온 참여·여행 만들기·프로필 수정은 탈퇴를 기다렸다가 거절한다 */
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void writeWhileWithdrawingTest() throws Exception {
		Long joiner = signUp("withdraw-" + UUID.randomUUID() + "@test.com", "참여자");
		String code = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		try {
			List<Runnable> writes = List.of(
				() -> tripMemberService.createTripMember(joiner, new JoinTripRequestDto(code)),
				() -> tripService.createTrip(new CreateTripRequestDto("늦은 여행", 1), joiner),
				() -> memberService.updateMember(joiner,
					new UpdateMemberRequestDto(null, "홍길동", "004", "1234567890")));
			for (Runnable write : writes) {
				jdbcTemplate.update("UPDATE member SET kakao_id = NULL, email = ? WHERE member_id = ?",
					"withdraw-" + UUID.randomUUID() + "@test.com", joiner);

				Throwable error = overlap(() -> memberWithdrawalService.deleteMember(joiner), write);

				assertThat(error).isInstanceOfSatisfying(CustomException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
				assertThat(activeTripCount(joiner)).isZero();
				assertThat(memberService.getMember(joiner).getAccountNum()).isNull();
			}
		} finally {
			cleanUp(joiner);
		}
	}

	/** 방장을 넘겨받을 사람이 동시에 나가면, 탈퇴는 기다렸다가 남은 사람에게 넘긴다 */
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void deleteHostWhileCandidateLeavesTest() throws Exception {
		Long third = signUp("withdraw-" + UUID.randomUUID() + "@test.com", "셋째");
		String code = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		tripMemberService.createTripMember(third, new JoinTripRequestDto(code));
		try {
			overlap(() -> tripMemberService.deleteTripMember(guest, tripId),
				() -> memberWithdrawalService.deleteMember(host));

			assertThat(tripMemberService.getActiveTripMember(tripId, third).getRole()).isEqualTo(TripRole.HOST);
		} finally {
			cleanUp(third);
		}
	}

	/** 방장을 넘겨받는 중에 나가려 하면, 기다렸다가 방장은 나갈 수 없다고 거절한다 */
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void leaveWhileBecomingHostTest() throws Exception {
		try {
			Throwable error = overlap(() -> memberWithdrawalService.deleteMember(host),
				() -> tripMemberService.deleteTripMember(guest, tripId));

			assertThat(error).isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.HOST_CANNOT_LEAVE));
		} finally {
			cleanUp();
		}
	}

	/** 혼자인 방장의 탈퇴 중에 누가 참여하면, 탈퇴는 기다렸다가 여행을 지우지 않고 방장을 넘긴다 */
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void deleteOnlyHostWhileJoiningTest() throws Exception {
		tripMemberService.deleteTripMember(guest, tripId);
		Long joiner = signUp("withdraw-" + UUID.randomUUID() + "@test.com", "참여자");
		String code = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		try {
			overlap(() -> tripMemberService.createTripMember(joiner, new JoinTripRequestDto(code)),
				() -> memberWithdrawalService.deleteMember(host));

			assertThat(tripMemberService.getActiveTripMember(tripId, joiner).getRole()).isEqualTo(TripRole.HOST);
		} finally {
			cleanUp(joiner);
		}
	}

	/** 혼자인 여행이 지워지는 중에 참여하면, 기다렸다가 없는 초대 코드로 거절한다 */
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void joinWhileDeletingTripTest() throws Exception {
		tripMemberService.deleteTripMember(guest, tripId);
		Long joiner = signUp("withdraw-" + UUID.randomUUID() + "@test.com", "참여자");
		String code = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		try {
			Throwable error = overlap(() -> memberWithdrawalService.deleteMember(host),
				() -> tripMemberService.createTripMember(joiner, new JoinTripRequestDto(code)));

			assertThat(error).isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INVITATION_CODE));
		} finally {
			cleanUp(joiner);
		}
	}

	/**
	 * first를 커밋 직전에 멈춰 둔 채 second를 시작하고, 잠시 뒤 first를 커밋한다.
	 * second가 던진 예외를 돌려준다(성공하면 null)
	 */
	private Throwable overlap(Runnable first, Runnable second) throws Exception {
		CountDownLatch firstDone = new CountDownLatch(1);
		CountDownLatch commit = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<?> firstResult = executor.submit(() -> transactionTemplate.executeWithoutResult(status -> {
				first.run();
				firstDone.countDown();
				await(commit);
			}));
			assertThat(firstDone.await(10, TimeUnit.SECONDS)).isTrue();
			Future<?> secondResult = executor.submit(second);
			try {
				secondResult.get(1, TimeUnit.SECONDS);
			} catch (TimeoutException | ExecutionException e) {
				// 기다리는 중이면 정상이고, 예외는 아래에서 다시 받는다
			} finally {
				commit.countDown();
			}
			firstResult.get(10, TimeUnit.SECONDS);
			try {
				secondResult.get(10, TimeUnit.SECONDS);
				return null;
			} catch (ExecutionException e) {
				return e.getCause();
			}
		}
	}

	private void await(CountDownLatch latch) {
		try {
			latch.await(10, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	private int activeTripCount(Long memberId) {
		return jdbcTemplate.queryForObject(
			"SELECT count(*) FROM trip_member WHERE member_id = ? AND left_at IS NULL", Integer.class, memberId);
	}

	/** 되돌려지지 않는 테스트에서 만든 데이터를 지운다 */
	private void cleanUp(Long... extraMemberIds) {
		List<Long> ids = new ArrayList<>(List.of(extraMemberIds));
		ids.add(host);
		ids.add(guest);
		for (Long id : ids) {
			jdbcTemplate.update("DELETE FROM trip WHERE trip_id IN "
				+ "(SELECT trip_id FROM trip_member WHERE member_id = ?)", id);
		}
		ids.forEach(id -> jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", id));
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
