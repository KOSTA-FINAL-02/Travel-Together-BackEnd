package com.traveltogether.assistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.traveltogether.assistant.dto.response.GetAssistantMessageResponseDto;
import com.traveltogether.assistant.dto.response.RecommendedPlaceResponseDto;
import com.traveltogether.assistant.tool.PlaceTools;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.notification.client.ExpoPushClient;
import com.traveltogether.notification.client.ExpoPushClient.ExpoMessage;
import com.traveltogether.notification.dto.request.CreatePushTokenRequestDto;
import com.traveltogether.notification.dto.response.GetNotificationResponseDto;
import com.traveltogether.notification.enums.NotificationType;
import com.traveltogether.notification.service.NotificationService;
import com.traveltogether.notification.service.PushTokenService;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;
import com.traveltogether.weather.enums.OutdoorHazard;
import com.traveltogether.weather.service.WeatherService;

/**
 * 날씨 확인에서 비서 대화, 알림, 푸시까지 이어지는 통합 테스트. 로컬 PostgreSQL(장소 데이터 포함)·Redis와 .env가 필요하고,
 * 예보와 Expo 호출만 mock이다. 다른 여행과 겹치지 않게 먼 미래 날짜를 쓴다
 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
class WeatherRecommendationIntegrationTest {

	private static final LocalDate TODAY = LocalDate.of(2099, 5, 1);
	private static final int PUSH_WAIT_MS = 5000;
	private static final int NO_PUSH_WAIT_MS = 500;
	/** 겹치는 순서가 만들어지지 않았을 때 테스트를 끝내기 위한 시간 제한 */
	private static final int LEAVE_WAIT_MS = 10000;

	@MockitoBean
	private ExpoPushClient expoPushClient;
	@MockitoBean
	private WeatherService weatherService;
	@MockitoSpyBean
	private PlaceTools placeTools;

	@Autowired
	private WeatherRecommendationService weatherRecommendationService;
	@Autowired
	private AssistantService assistantService;
	@Autowired
	private NotificationService notificationService;
	@Autowired
	private PushTokenService pushTokenService;
	@MockitoSpyBean
	private MemberService memberService;
	@Autowired
	private TripService tripService;
	@Autowired
	private TripMemberService tripMemberService;
	@Autowired
	private TransactionTemplate transactionTemplate;
	@Autowired
	private SessionService sessionService;
	@Autowired
	private JdbcTemplate jdbcTemplate;

	private Long memberId;
	private Long guestId;
	private Long tripId;
	private Long courseId;
	private String token;

	@BeforeEach
	void setUp() {
		memberId = memberService.signUp(
			new CreateMemberRequestDto("weather-" + UUID.randomUUID() + "@test.com", "password1!", "날씨"));
		token = "ExponentPushToken[" + UUID.randomUUID() + "]";
		pushTokenService.createPushToken(memberId, new CreatePushTokenRequestDto(token));
		tripId = tripService.createTrip(new CreateTripRequestDto("날씨 테스트", 1), memberId);
		courseId = jdbcTemplate.queryForObject("SELECT course_id FROM course WHERE trip_id = ?", Long.class, tripId);
		jdbcTemplate.update("UPDATE course SET date = ? WHERE course_id = ?", TODAY.plusDays(3), courseId);
	}

	@AfterEach
	void tearDown() {
		sessionService.delete(tripId + ":" + memberId);
		jdbcTemplate.update("DELETE FROM trip WHERE trip_id = ?", tripId);
		jdbcTemplate.update("DELETE FROM push_token WHERE member_id = ?", memberId);
		jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", memberId);
		if (guestId != null) {
			sessionService.delete(tripId + ":" + guestId);
			jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", guestId);
		}
	}

	/** 비가 많이 오면 대화에 실내 장소 카드가 남고 알림과 푸시가 간다. 다음 날 다시 확인해도 한 번만 보낸다 */
	@Test
	void createWeatherRecommendationsTest() {
		addPlace("%해수욕장");
		when(weatherService.getOutdoorHazard(any(), any(), any(), eq(TODAY.plusDays(3))))
			.thenReturn(Optional.of(OutdoorHazard.RAIN));

		weatherRecommendationService.createWeatherRecommendations(TODAY);
		weatherRecommendationService.createWeatherRecommendations(TODAY.plusDays(1));

		List<GetAssistantMessageResponseDto> messages = assistantService.getAssistantMessages(memberId, tripId);
		assertThat(messages).singleElement().satisfies(message -> {
			assertThat(message.isMine()).isFalse();
			assertThat(message.messageId()).startsWith("weather-" + courseId + "-");
			assertThat(message.content()).startsWith("5월 4일(월) 1일차에 비가 많이 올 것 같아요.");
			assertThat(message.recommendedPlaces()).isNotEmpty().hasSizeLessThanOrEqualTo(5)
				.extracting(RecommendedPlaceResponseDto::placeName).allMatch(name -> !name.contains("해수욕장"));
		});

		assertThat(notificationService.getNotifications(memberId, null, 10)).singleElement()
			.satisfies(notification -> {
				assertThat(notification.notificationType()).isEqualTo(NotificationType.WEATHER_RECOMMENDED);
				assertThat(notification.targetId()).isEqualTo(courseId);
			});
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<ExpoMessage>> pushes = ArgumentCaptor.forClass(List.class);
		verify(expoPushClient, timeout(PUSH_WAIT_MS)).send(pushes.capture());
		assertThat(pushes.getValue()).extracting(ExpoMessage::to).containsExactly(token);
		assertThat(pushes.getValue().getFirst().data())
			.containsAllEntriesOf(Map.of("notification_type", "WEATHER_RECOMMENDED", "trip_id", tripId));
	}

	/** 첫 실외 장소는 맑아도 다른 실외 장소에 비가 많이 오면, 비가 오는 곳 근처를 추천한다 */
	@Test
	void hazardAtLaterPlaceTest() {
		addPlace("%해수욕장");
		Map<String, Object> far = jdbcTemplate.queryForMap("""
			SELECT place_id, place_name, x FROM place WHERE place_name = '협재해수욕장' AND region_id IS NOT NULL
			AND place_id NOT IN (SELECT place_id FROM course_place WHERE course_id = ?) LIMIT 1""", courseId);
		jdbcTemplate.update("INSERT INTO course_place (course_id, place_id, section, position) VALUES (?, ?, 'MORNING', 2)",
			courseId, far.get("place_id"));
		BigDecimal farX = (BigDecimal)far.get("x");
		when(weatherService.getOutdoorHazard(any(), any(), any(), any())).thenAnswer(call ->
			farX.compareTo(call.getArgument(0)) == 0 ? Optional.of(OutdoorHazard.RAIN) : Optional.empty());

		weatherRecommendationService.createWeatherRecommendations(TODAY);

		assertThat(assistantService.getAssistantMessages(memberId, tripId)).singleElement().satisfies(message ->
			assertThat(message.recommendedPlaces()).isNotEmpty()
				.extracting(RecommendedPlaceResponseDto::nearPlaceName).containsOnly((String)far.get("place_name")));
		assertThat(notificationService.getNotifications(memberId, null, 10)).hasSize(1);
	}

	/** 날씨가 괜찮으면 아무것도 보내지 않는다 */
	@Test
	void goodWeatherTest() {
		addPlace("%해수욕장");
		when(weatherService.getOutdoorHazard(any(), any(), any(), any())).thenReturn(Optional.empty());

		weatherRecommendationService.createWeatherRecommendations(TODAY);

		assertNothingSent();
	}

	/** 실외 장소가 없으면 예보도 조회하지 않는다 */
	@Test
	void indoorOnlyTest() {
		addPlace("%박물관");

		weatherRecommendationService.createWeatherRecommendations(TODAY);

		verify(weatherService, never()).getOutdoorHazard(any(), any(), any(), any());
		assertNothingSent();
	}

	/** 멤버가 나가면서 알림과 대화를 지운 뒤 커밋하기 전에 추천이 겹쳐도, 나간 멤버에게는 아무것도 남지 않는다 */
	@Test
	void leaveDuringRecommendationTest() throws Exception {
		addPlace("%해수욕장");
		when(weatherService.getOutdoorHazard(any(), any(), any(), any())).thenReturn(Optional.of(OutdoorHazard.RAIN));
		joinGuest();

		CountDownLatch cleaned = new CountDownLatch(1);
		CountDownLatch lockRequested = new CountDownLatch(1);
		CompletableFuture<Void> leave = CompletableFuture.runAsync(() -> transactionTemplate.executeWithoutResult(status -> {
			tripMemberService.deleteTripMember(guestId, tripId);
			// 정리 리스너보다 나중에 등록해, 정리가 끝난 뒤에 커밋을 미룬다
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void beforeCommit(boolean readOnly) {
					cleaned.countDown();
					await(lockRequested);
				}
			});
		}));
		assertThat(await(cleaned)).isTrue();
		// 나가기는 이미 잠갔으므로, 이제부터 손님을 잠그는 것은 추천뿐이다
		doAnswer(call -> {
			lockRequested.countDown();
			return call.callRealMethod();
		}).when(AopTestUtils.<MemberService>getUltimateTargetObject(memberService)).lockMember(guestId);
		CompletableFuture<Void> recommend = CompletableFuture.runAsync(
			() -> weatherRecommendationService.createWeatherRecommendations(TODAY));
		boolean isLockRequested = await(lockRequested);
		leave.get(LEAVE_WAIT_MS, TimeUnit.MILLISECONDS);
		recommend.get(LEAVE_WAIT_MS, TimeUnit.MILLISECONDS);

		assertThat(isLockRequested).isTrue();
		assertThat(notificationService.getNotifications(guestId, null, 10)).isEmpty();
		assertThat(sessionService.findById(tripId + ":" + guestId)).isNull();
		assertThat(notificationService.getNotifications(memberId, null, 10)).hasSize(1);
	}

	/** 예보를 조회하는 동안 첫 멤버가 나가도 남은 멤버는 추천을 받는다 */
	@Test
	void firstMemberLeavesDuringForecastTest() {
		addPlace("%해수욕장");
		joinGuest();
		Long firstId = getFirstMemberId();
		when(weatherService.getOutdoorHazard(any(), any(), any(), any())).thenAnswer(call -> {
			leave(firstId);
			return Optional.of(OutdoorHazard.RAIN);
		});

		weatherRecommendationService.createWeatherRecommendations(TODAY);

		assertOnlyOtherMemberNotified(firstId);
	}

	/** 장소를 찾기 직전에 첫 멤버가 나가면 다음 멤버로 다시 찾는다 */
	@Test
	void firstMemberLeavesBeforeSearchTest() {
		addPlace("%해수욕장");
		joinGuest();
		Long firstId = getFirstMemberId();
		when(weatherService.getOutdoorHazard(any(), any(), any(), any())).thenReturn(Optional.of(OutdoorHazard.RAIN));
		doAnswer(call -> {
			leave(firstId);
			return call.callRealMethod();
		}).when(placeTools).recommendIndoor(any(), any(), any());

		weatherRecommendationService.createWeatherRecommendations(TODAY);

		assertOnlyOtherMemberNotified(firstId);
	}

	private void joinGuest() {
		guestId = memberService.signUp(
			new CreateMemberRequestDto("weather-" + UUID.randomUUID() + "@test.com", "password1!", "손님"));
		tripMemberService.createTripMember(guestId, new JoinTripRequestDto(jdbcTemplate.queryForObject(
			"SELECT invitation_code FROM trip WHERE trip_id = ?", String.class, tripId)));
	}

	private Long getFirstMemberId() {
		return tripMemberService.getActiveTripMembers(tripId).getFirst().getMember().getId();
	}

	/** 방장은 나갈 수 없어 나간 상태만 만든다 */
	private void leave(Long leavingId) {
		jdbcTemplate.update("UPDATE trip_member SET left_at = now() WHERE trip_id = ? AND member_id = ?", tripId,
			leavingId);
	}

	private void assertOnlyOtherMemberNotified(Long leftId) {
		Long otherId = leftId.equals(memberId) ? guestId : memberId;
		assertThat(notificationService.getNotifications(otherId, null, 10)).hasSize(1);
		assertThat(sessionService.findById(tripId + ":" + otherId)).isNotNull();
		assertThat(notificationService.getNotifications(leftId, null, 10)).isEmpty();
		assertThat(sessionService.findById(tripId + ":" + leftId)).isNull();
	}

	private boolean await(CountDownLatch latch) {
		try {
			return latch.await(LEAVE_WAIT_MS, TimeUnit.MILLISECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

	private void assertNothingSent() {
		assertThat(assistantService.getAssistantMessages(memberId, tripId)).isEmpty();
		List<GetNotificationResponseDto> notifications = notificationService.getNotifications(memberId, null, 10);
		assertThat(notifications).isEmpty();
		verify(expoPushClient, after(NO_PUSH_WAIT_MS).never()).send(anyList());
	}

	/** 이름이 맞는 관광지 하나를 코스에 담고, 여행 지역을 그 장소의 지역으로 바꾼다. 장소 데이터가 없으면(GitHub Actions) 테스트를 건너뛴다 */
	private void addPlace(String namePattern) {
		assumeTrue(jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM place)", Boolean.class),
			"장소 데이터가 없으면 건너뛴다");
		Map<String, Object> place = jdbcTemplate.queryForMap("""
			SELECT p.place_id, p.region_id FROM place p JOIN category c ON c.category_id = p.category_id
			WHERE c.code = 'TOUR' AND p.source = 'TOUR' AND p.region_id IS NOT NULL AND p.place_name LIKE ?
			ORDER BY p.place_id LIMIT 1""", namePattern);
		jdbcTemplate.update("UPDATE trip SET region_id = ? WHERE trip_id = ?", place.get("region_id"), tripId);
		jdbcTemplate.update("INSERT INTO course_place (course_id, place_id, section, position) VALUES (?, ?, 'MORNING', 1)",
			courseId, place.get("place_id"));
	}
}
