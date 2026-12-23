package com.traveltogether.notification.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.RestClientException;

import com.traveltogether.notification.client.ExpoPushClient;
import com.traveltogether.notification.client.ExpoPushClient.Details;
import com.traveltogether.notification.client.ExpoPushClient.ExpoMessage;
import com.traveltogether.notification.client.ExpoPushClient.ExpoResult;
import com.traveltogether.notification.event.PushRequestedEvent.PushMessage;
import com.traveltogether.notification.service.PushService;
import com.traveltogether.notification.service.PushTokenService;

/** 푸시 발송과 결과 처리 테스트. Expo 호출은 mock으로 대체한다 */
class PushServiceImplTest {

	private final ExpoPushClient expoPushClient = mock(ExpoPushClient.class);
	private final PushTokenService pushTokenService = mock(PushTokenService.class);
	private final PushService pushService = new PushServiceImpl(expoPushClient, pushTokenService);

	/** 100건씩 나눠 보내고, 한 묶음이 실패해도 다음 묶음은 보낸다 */
	@Test
	void sendPushMessagesBatchTest() {
		givenTokens(IntStream.range(0, 150).mapToObj(i -> "t" + i).toList());
		when(expoPushClient.send(anyList())).thenThrow(new RestClientException("down"))
			.thenAnswer(invocation -> invocation.<List<ExpoMessage>>getArgument(0).stream()
				.map(message -> ok(message.to())).toList());

		pushService.sendPushMessages(List.of(message()));

		ArgumentCaptor<List<ExpoMessage>> batches = ArgumentCaptor.captor();
		verify(expoPushClient, times(2)).send(batches.capture());
		assertThat(batches.getAllValues()).extracting(List::size).containsExactly(100, 50);
	}

	/** 등록된 기기가 없으면 Expo를 부르지 않는다 */
	@Test
	void sendPushMessagesWithoutTokenTest() {
		when(pushTokenService.getTokens(any())).thenReturn(Map.of());

		pushService.sendPushMessages(List.of(message()));

		verify(expoPushClient, never()).send(anyList());
	}

	/** 접수에서 DeviceNotRegistered인 토큰만 지운다. 다른 오류의 토큰은 남긴다 */
	@Test
	void sendPushMessagesUnregisteredTest() {
		givenTokens(List.of("alive", "gone", "tooBig"));
		when(expoPushClient.send(anyList()))
			.thenReturn(List.of(ok("r1"), error("DeviceNotRegistered"), error("MessageTooBig")));

		pushService.sendPushMessages(List.of(message()));

		verify(pushTokenService).deleteUnregisteredPushToken(eq("gone"), any());
		verify(pushTokenService, times(1)).deleteUnregisteredPushToken(anyString(), any());
	}

	/** 15분이 지나야 최종 결과를 확인하고, 한 번 확인한 결과는 다시 묻지 않는다 */
	@Test
	void checkReceiptsTest() {
		givenTokens(List.of("alive", "gone"));
		when(expoPushClient.send(anyList())).thenReturn(List.of(ok("r1"), ok("r2")));
		when(expoPushClient.getReceipts(List.of("r1", "r2")))
			.thenReturn(Map.of("r1", ok(null), "r2", error("DeviceNotRegistered")));
		pushService.sendPushMessages(List.of(message()));

		pushService.checkReceipts(LocalDateTime.now().plusMinutes(14));
		verify(expoPushClient, never()).getReceipts(anyList());

		pushService.checkReceipts(LocalDateTime.now().plusMinutes(16));
		pushService.checkReceipts(LocalDateTime.now().plusMinutes(17));
		verify(expoPushClient, times(1)).getReceipts(anyList());
		verify(pushTokenService).deleteUnregisteredPushToken(eq("gone"), any());
		verify(pushTokenService, times(1)).deleteUnregisteredPushToken(anyString(), any());
	}

	private void givenTokens(List<String> tokens) {
		when(pushTokenService.getTokens(any())).thenReturn(Map.of(1L, tokens));
	}

	private PushMessage message() {
		return new PushMessage(1L, "제목", "내용", Map.of());
	}

	private ExpoResult ok(String id) {
		return new ExpoResult("ok", id, null, null);
	}

	private ExpoResult error(String error) {
		return new ExpoResult("error", null, null, new Details(error));
	}
}
