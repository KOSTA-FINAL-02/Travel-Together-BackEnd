package com.traveltogether.notification.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.enums.MessageType;
import com.traveltogether.chat.service.ChatService;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto.SplitRequestDto;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.dto.request.CreateMemberBlockRequestDto;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.request.ReissueTokenRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.service.MemberBlockService;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.notification.client.ExpoPushClient;
import com.traveltogether.notification.client.ExpoPushClient.ExpoMessage;
import com.traveltogether.notification.client.ExpoPushClient.ExpoResult;
import com.traveltogether.notification.dto.request.CreatePushTokenRequestDto;
import com.traveltogether.notification.dto.request.DeletePushTokenRequestDto;
import com.traveltogether.notification.dto.request.ReadNotificationsRequestDto;
import com.traveltogether.notification.dto.response.GetNotificationResponseDto;
import com.traveltogether.notification.enums.NotificationType;
import com.traveltogether.notification.service.NotificationService;
import com.traveltogether.notification.service.PushTokenService;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateChatNotificationRequestDto;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;
import com.traveltogether.vote.dto.request.CreateVoteRequestDto;
import com.traveltogether.vote.enums.VoteType;
import com.traveltogether.vote.service.VoteService;

/**
 * 투표·지출·정산·채팅에서 알림과 푸시까지 이어지는 통합 테스트. 로컬 PostgreSQL·Redis와 .env가 필요하고, Expo 호출만 mock이다.
 * 회원 셋(방장, 게스트 둘)과 여행을 만들고, 끝나면 지운다
 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
class NotificationIntegrationTest {

	private static final String PASSWORD = "password1!";
	private static final int PUSH_WAIT_MS = 5000;
	/** 푸시가 나가지 않는 것을 확인할 때 기다리는 시간 */
	private static final int NO_PUSH_WAIT_MS = 500;

	@MockitoBean
	private ExpoPushClient expoPushClient;

	@Autowired
	private MemberService memberService;
	@Autowired
	private TripService tripService;
	@Autowired
	private TripMemberService tripMemberService;
	@Autowired
	private TripRepository tripRepository;
	@Autowired
	private VoteService voteService;
	@Autowired
	private ExpenseService expenseService;
	@Autowired
	private SettlementService settlementService;
	@Autowired
	private ChatService chatService;
	@Autowired
	private NotificationService notificationService;
	@Autowired
	private MemberBlockService memberBlockService;
	@MockitoSpyBean
	private PushTokenService pushTokenService;
	@Autowired
	private TransactionTemplate transactionTemplate;
	@Autowired
	private JdbcTemplate jdbcTemplate;

	private final List<Long> memberIds = new ArrayList<>();
	private Long tripId;
	private Long host;
	private Long guest;
	private Long other;

	@BeforeEach
	void setUp() {
		when(expoPushClient.send(anyList())).thenAnswer(invocation -> invocation.<List<ExpoMessage>>getArgument(0)
			.stream().map(message -> new ExpoResult("ok", UUID.randomUUID().toString(), null, null)).toList());
		host = signUp("방장");
		guest = signUp("게스트");
		other = signUp("다른이");
		tripId = tripService.createTrip(new CreateTripRequestDto("알림 테스트", 1), host);
		String invitationCode = tripRepository.findById(tripId).orElseThrow().getInvitationCode();
		tripMemberService.createTripMember(guest, new JoinTripRequestDto(invitationCode));
		tripMemberService.createTripMember(other, new JoinTripRequestDto(invitationCode));
	}

	@AfterEach
	void tearDown() {
		if (tripId != null) {
			// 예전에 만든 DB는 투표 항목이 여행과 함께 지워지지 않아 먼저 지운다
			jdbcTemplate.update("""
				DELETE FROM vote_option WHERE vote_id IN (SELECT v.vote_id FROM vote v
				JOIN trip_member tm ON tm.trip_member_id = v.trip_member_id WHERE tm.trip_id = ?)""", tripId);
			jdbcTemplate.update("DELETE FROM trip WHERE trip_id = ?", tripId);
		}
		for (Long id : memberIds) {
			jdbcTemplate.update("DELETE FROM member_block WHERE member_id = ? OR blocked_member_id = ?", id, id);
		}
		for (Long id : memberIds) {
			jdbcTemplate.update("DELETE FROM push_token WHERE member_id = ?", id);
			jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", id);
		}
	}

	/** 투표를 만들면 본인을 뺀 멤버에게 알림이 남고 푸시가 한 번만 간다. 채팅방의 투표 카드는 푸시를 보내지 않는다 */
	@Test
	void createVoteTest() {
		Long voteId = createVote();

		List<ExpoMessage> pushes = sentPushes();
		assertThat(pushes).extracting(ExpoMessage::to).containsExactlyInAnyOrder(token(guest), token(other));
		GetNotificationResponseDto notification = notifications(guest).getFirst();
		assertThat(notification.notificationType()).isEqualTo(NotificationType.VOTE_CREATED);
		assertThat(notification.targetId()).isEqualTo(voteId);
		assertThat(notification.tripName()).isEqualTo("알림 테스트");
		assertThat(notification.content()).isEqualTo("방장님이 투표를 만들었습니다: 여기 갈까?");
		assertThat(notification.readAt()).isNull();
		ExpoMessage guestPush = pushes.stream().filter(push -> push.to().equals(token(guest))).findFirst().orElseThrow();
		assertThat(guestPush.title()).isEqualTo("알림 테스트");
		assertThat(guestPush.data()).containsEntry("notification_id", notification.notificationId())
			.containsEntry("trip_id", tripId).containsEntry("target_id", voteId);
		assertThat(notifications(host)).isEmpty();
		assertThat(chatService.getMessages(host, tripId, null, 10).getLast().messageType()).isEqualTo(MessageType.VOTE);
		verify(expoPushClient, after(NO_PUSH_WAIT_MS).times(1)).send(anyList());
	}

	/** 지출은 보낼 돈이 생긴 멤버에게만, 정산 완료는 상대에게만 간다. 같은 완료 요청을 다시 보내면 알리지 않는다 */
	@Test
	void expenseAndSettlementTest() {
		createExpense();

		assertThat(sentPushes()).extracting(ExpoMessage::to).containsExactly(token(guest));
		assertThat(notifications(guest)).extracting(GetNotificationResponseDto::content)
			.containsExactly("방장님이 지출을 등록했습니다: 저녁 (보낼 돈 10,000원)");
		assertThat(notifications(other)).isEmpty();

		settlementService.updateSettlement(host, tripId, guest, true);
		settlementService.updateSettlement(host, tripId, guest, true);

		assertThat(notifications(guest)).extracting(GetNotificationResponseDto::content)
			.containsExactly("방장님이 받을 정산을 완료했습니다 (10,000원)", "방장님이 지출을 등록했습니다: 저녁 (보낼 돈 10,000원)");
		assertThat(notifications(host)).isEmpty();
	}

	/** 채팅 푸시는 보낸 사람을 차단한 멤버에게 가지 않는다. 보낸 사람이 차단한 멤버에게는 간다 */
	@Test
	void chatBlockedSenderTest() {
		memberBlockService.createMemberBlock(other, new CreateMemberBlockRequestDto(host));
		memberBlockService.createMemberBlock(host, new CreateMemberBlockRequestDto(guest));

		chatService.createMessage(host, tripId, new CreateMessageRequestDto("안녕"));

		assertThat(sentPushes()).extracting(ExpoMessage::to).containsExactly(token(guest));
	}

	/** 채팅은 알림을 끈 멤버와 보낸 사람을 빼고 푸시만 보내며, 알림 목록에는 남기지 않는다 */
	@Test
	void chatTest() {
		tripMemberService.updateChatNotification(other, tripId, new UpdateChatNotificationRequestDto(false));

		chatService.createMessage(host, tripId, new CreateMessageRequestDto("가".repeat(150)));

		List<ExpoMessage> pushes = sentPushes();
		assertThat(pushes).extracting(ExpoMessage::to).containsExactly(token(guest));
		assertThat(pushes.getFirst().title()).isEqualTo("방장");
		assertThat(pushes.getFirst().body()).isEqualTo("알림 테스트\n" + "가".repeat(100) + "…");
		assertThat(notifications(guest)).isEmpty();
	}

	/** 롤백되면 알림도 남지 않고 푸시도 나가지 않는다 */
	@Test
	void rollbackTest() {
		transactionTemplate.executeWithoutResult(status -> {
			createVote();
			status.setRollbackOnly();
		});

		verify(expoPushClient, after(NO_PUSH_WAIT_MS).never()).send(anyList());
		assertThat(notifications(guest)).isEmpty();
		assertThat(chatService.getMessages(host, tripId, null, 10)).extracting(GetMessageResponseDto::messageType)
			.doesNotContain(MessageType.VOTE);
	}

	/** Expo가 실패해도 투표는 만들어지고 알림은 남는다 */
	@Test
	void expoFailureTest() {
		when(expoPushClient.send(anyList())).thenThrow(new RestClientException("down"));

		Long voteId = createVote();

		verify(expoPushClient, timeout(PUSH_WAIT_MS)).send(anyList());
		assertThat(voteService.getVotes(host, tripId)).hasSize(1);
		assertThat(notifications(guest)).extracting(GetNotificationResponseDto::targetId).containsExactly(voteId);
	}

	/** 읽으면 처음 읽은 시각이 남고, 남의 알림은 읽을 수 없다. before_id보다 오래된 알림만 이어서 조회한다 */
	@Test
	void readAndPageTest() {
		createVote();
		createVote();
		List<GetNotificationResponseDto> all = notifications(guest);
		assertThat(all).hasSize(2);
		Long latestId = all.getFirst().notificationId();

		assertThat(notificationService.getNotifications(guest, latestId, 10))
			.extracting(GetNotificationResponseDto::notificationId).containsExactly(all.getLast().notificationId());

		notificationService.readNotification(guest, latestId);
		LocalDateTime readAt = notifications(guest).getFirst().readAt();
		assertThat(readAt).isNotNull();
		notificationService.readNotification(guest, latestId);
		assertThat(notifications(guest).getFirst().readAt()).isEqualTo(readAt);

		assertThatThrownBy(() -> notificationService.readNotification(other, latestId))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
	}

	/** 그 여행의 같은 종류 알림만 모두 읽음이 된다. 이미 읽은 알림은 처음 읽은 시각이 남는다 */
	@Test
	void readNotificationsTest() {
		createVote();
		createVote();
		createExpense();
		Long firstVoteId = notifications(guest).getLast().notificationId();
		notificationService.readNotification(guest, firstVoteId);
		LocalDateTime firstReadAt = notifications(guest).getLast().readAt();

		notificationService.readNotifications(guest,
			new ReadNotificationsRequestDto(-1L, NotificationType.VOTE_CREATED));
		assertThat(notifications(guest)).filteredOn(notification -> notification.readAt() == null).hasSize(2);

		notificationService.readNotifications(guest,
			new ReadNotificationsRequestDto(tripId, NotificationType.VOTE_CREATED));

		assertThat(notifications(guest)).filteredOn(notification -> notification.readAt() == null)
			.extracting(GetNotificationResponseDto::notificationType).containsExactly(NotificationType.EXPENSE_CREATED);
		assertThat(notifications(guest).getLast().readAt()).isEqualTo(firstReadAt);
		assertThat(notifications(other)).hasSize(2).allMatch(notification -> notification.readAt() == null);
	}

	/** 여행을 나가면 그 회원의 그 여행 알림만 지운다 */
	@Test
	void leaveTripTest() {
		createVote();

		tripMemberService.deleteTripMember(guest, tripId);

		assertThat(notifications(guest)).isEmpty();
		assertThat(notifications(other)).hasSize(1);
	}

	/** 여행을 삭제하면 그 여행의 알림도 지워진다 */
	@Test
	void deleteTripTest() {
		createExpense();
		assertThat(notifications(guest)).hasSize(1);

		tripService.deleteTrip(host, tripId);

		assertThat(notifications(guest)).isEmpty();
	}

	/** 비밀번호를 바꾸면 그 회원의 토큰만 모두 지운다 */
	@Test
	void updatePasswordTest() {
		memberService.updatePassword(guest, new UpdateMemberPasswordRequestDto(PASSWORD, "password2!"));

		assertThat(pushTokenService.getTokens(List.of(guest, other))).containsOnlyKeys(other);
	}

	/** 푸시 토큰을 지우지 못해 비밀번호 변경이 실패하면 다른 기기의 로그인도 풀리지 않는다 */
	@Test
	void updatePasswordPushTokenFailureTest() {
		String email = jdbcTemplate.queryForObject("SELECT email FROM member WHERE member_id = ?", String.class, guest);
		String refreshToken = memberService.login(new LoginMemberRequestDto(email, PASSWORD)).refreshToken();
		doThrow(new IllegalStateException("down")).when(pushTokenService).deletePushTokens(guest);

		assertThatThrownBy(() -> memberService.updatePassword(guest,
			new UpdateMemberPasswordRequestDto(PASSWORD, "password2!"))).isInstanceOf(IllegalStateException.class);

		assertThat(memberService.reissueToken(new ReissueTokenRequestDto(refreshToken)).refreshToken()).isNotBlank();
		assertThat(memberService.login(new LoginMemberRequestDto(email, PASSWORD)).refreshToken()).isNotBlank();
	}

	/** 같은 기기에서 다른 회원이 로그인하면 토큰 주인이 바뀌고, 이전 주인은 그 토큰을 지울 수 없다 */
	@Test
	void pushTokenOwnerTest() {
		String device = token(guest);
		pushTokenService.createPushToken(other, new CreatePushTokenRequestDto(device));

		pushTokenService.deletePushToken(guest, new DeletePushTokenRequestDto(device));
		assertThat(pushTokenService.getTokens(List.of(guest, other)).get(other))
			.containsExactlyInAnyOrder(device, token(other));

		pushTokenService.deletePushToken(other, new DeletePushTokenRequestDto(device));
		assertThat(pushTokenService.getTokens(List.of(guest, other)).get(other)).containsExactly(token(other));
	}

	/** 발송한 뒤 다시 등록된 토큰은 지우지 않는다 */
	@Test
	void deleteUnregisteredPushTokenTest() {
		pushTokenService.deleteUnregisteredPushToken(token(guest), LocalDateTime.now().minusHours(1));
		assertThat(pushTokenService.getTokens(List.of(guest))).containsOnlyKeys(guest);

		pushTokenService.deleteUnregisteredPushToken(token(guest), LocalDateTime.now().plusSeconds(1));
		assertThat(pushTokenService.getTokens(List.of(guest))).isEmpty();
	}

	private Long createVote() {
		return voteService.createVote(host, tripId,
			new CreateVoteRequestDto("여기 갈까?", VoteType.PROS_CONS, null, null, null, false, null));
	}

	/** 방장이 3만 원을 결제하고 게스트만 1만 원을 보내야 하는 지출. 다른 멤버의 몫은 0원이다 */
	private void createExpense() {
		expenseService.createExpense(host, tripId, new CreateExpenseRequestDto("저녁", BigDecimal.valueOf(30000),
			LocalDate.now(), null, List.of(new SplitRequestDto(host, BigDecimal.valueOf(20000)),
			new SplitRequestDto(guest, BigDecimal.valueOf(10000)), new SplitRequestDto(other, BigDecimal.ZERO))));
	}

	private List<GetNotificationResponseDto> notifications(Long memberId) {
		return notificationService.getNotifications(memberId, null, 10);
	}

	/** 비동기로 나간 첫 푸시 묶음을 기다렸다가 돌려준다 */
	private List<ExpoMessage> sentPushes() {
		ArgumentCaptor<List<ExpoMessage>> captor = ArgumentCaptor.captor();
		verify(expoPushClient, timeout(PUSH_WAIT_MS)).send(captor.capture());
		return captor.getValue();
	}

	/** 회원을 만들고 기기 하나를 등록한다 */
	private Long signUp(String nickname) {
		Long id = memberService.signUp(
			new CreateMemberRequestDto("push-" + UUID.randomUUID() + "@test.com", PASSWORD, nickname));
		memberIds.add(id);
		pushTokenService.createPushToken(id, new CreatePushTokenRequestDto(token(id)));
		return id;
	}

	private String token(Long memberId) {
		return "ExponentPushToken[test-" + memberId + "]";
	}
}
