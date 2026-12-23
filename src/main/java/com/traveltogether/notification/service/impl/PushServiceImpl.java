package com.traveltogether.notification.service.impl;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import com.traveltogether.notification.client.ExpoPushClient;
import com.traveltogether.notification.client.ExpoPushClient.ExpoMessage;
import com.traveltogether.notification.client.ExpoPushClient.ExpoResult;
import com.traveltogether.notification.event.PushRequestedEvent.PushMessage;
import com.traveltogether.notification.service.PushService;
import com.traveltogether.notification.service.PushTokenService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Expo Push로 보내고 결과를 처리한다. 외부 호출 동안 DB 연결을 잡지 않도록 트랜잭션을 걸지 않는다 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushServiceImpl implements PushService {

	/** Expo 문서가 권하는 결과 확인 시점 */
	private static final Duration RECEIPT_DELAY = Duration.ofMinutes(15);
	/** 확인을 기다리는 푸시의 최대 개수. 넘으면 결과를 확인하지 않는다 */
	private static final int MAX_PENDING_RECEIPTS = 10_000;
	private static final String DEFAULT_SOUND = "default";

	private final ExpoPushClient expoPushClient;
	private final PushTokenService pushTokenService;

	/** 결과 확인을 기다리는 푸시. 메모리에만 두므로 서버를 다시 켜면 사라지고, 못 쓰는 토큰은 다음 발송에서 다시 걸러진다 */
	private final BlockingQueue<PendingReceipt> pendingReceipts = new LinkedBlockingQueue<>(MAX_PENDING_RECEIPTS);

	private record PendingReceipt(String id, String token, LocalDateTime sentAt) {
	}

	@Override
	public void sendPushMessages(List<PushMessage> messages) {
		if (messages.isEmpty()) {
			return;
		}
		Map<Long, List<String>> tokens = pushTokenService.getTokens(
			messages.stream().map(PushMessage::memberId).distinct().toList());
		List<ExpoMessage> expoMessages = messages.stream()
			.flatMap(message -> tokens.getOrDefault(message.memberId(), List.of()).stream()
				.map(token -> new ExpoMessage(token, message.title(), message.body(), message.data(), DEFAULT_SOUND)))
			.toList();
		for (int from = 0; from < expoMessages.size(); from += ExpoPushClient.MAX_MESSAGES) {
			send(expoMessages.subList(from, Math.min(from + ExpoPushClient.MAX_MESSAGES, expoMessages.size())));
		}
	}

	/** 한 묶음이 실패해도 다음 묶음은 보낸다 */
	private void send(List<ExpoMessage> messages) {
		LocalDateTime sentAt = LocalDateTime.now();
		List<ExpoResult> tickets;
		try {
			tickets = expoPushClient.send(messages);
		} catch (RestClientException e) {
			log.warn("[PUSH] SEND FAILED count={}", messages.size(), e);
			return;
		}
		for (int i = 0; i < tickets.size(); i++) {
			ExpoResult ticket = tickets.get(i);
			String token = messages.get(i).to();
			if (!ticket.isOk()) {
				handleError("TICKET", ticket, token, sentAt);
			} else if (ticket.id() != null && !pendingReceipts.offer(new PendingReceipt(ticket.id(), token, sentAt))) {
				log.warn("[PUSH] RECEIPT SKIPPED reason=QUEUE_FULL");
			}
		}
		log.debug("[PUSH] SENT count={}", messages.size());
	}

	@Override
	public void checkReceipts(LocalDateTime now) {
		LocalDateTime dueAt = now.minus(RECEIPT_DELAY);
		List<PendingReceipt> due = pollDue(dueAt);
		while (!due.isEmpty()) {
			checkReceipts(due);
			due = pollDue(dueAt);
		}
	}

	/** 보낸 순서대로 쌓이므로 앞에서부터 때가 된 것만 꺼낸다 */
	private synchronized List<PendingReceipt> pollDue(LocalDateTime dueAt) {
		List<PendingReceipt> due = new ArrayList<>();
		while (due.size() < ExpoPushClient.MAX_RECEIPTS) {
			PendingReceipt next = pendingReceipts.peek();
			if (next == null || next.sentAt().isAfter(dueAt)) {
				break;
			}
			due.add(pendingReceipts.poll());
		}
		return due;
	}

	private void checkReceipts(List<PendingReceipt> pending) {
		Map<String, ExpoResult> receipts;
		try {
			receipts = expoPushClient.getReceipts(pending.stream().map(PendingReceipt::id).toList());
		} catch (RestClientException e) {
			log.warn("[PUSH] RECEIPT CHECK FAILED count={}", pending.size(), e);
			return;
		}
		for (PendingReceipt item : pending) {
			ExpoResult receipt = receipts.get(item.id());
			if (receipt != null && !receipt.isOk()) {
				handleError("RECEIPT", receipt, item.token(), item.sentAt());
			}
		}
	}

	/** 토큰은 로그에 남기지 않는다. Expo의 오류 문구에도 토큰이 들어 있을 수 있어 오류 코드만 남긴다 */
	private void handleError(String step, ExpoResult result, String token, LocalDateTime sentAt) {
		if (result.isDeviceNotRegistered()) {
			pushTokenService.deleteUnregisteredPushToken(token, sentAt);
			log.info("[PUSH] {} TOKEN DELETED reason=DeviceNotRegistered", step);
			return;
		}
		log.warn("[PUSH] {} ERROR error={}", step, result.error());
	}
}
