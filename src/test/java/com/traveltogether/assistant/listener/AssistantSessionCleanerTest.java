package com.traveltogether.assistant.listener;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.traveltogether.trip.event.TripMemberLeftEvent;

/** 로컬 PostgreSQL과 .env가 필요하다. 실제 여행과 겹치지 않게 음수 id를 쓴다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
class AssistantSessionCleanerTest {

	@Autowired
	private AssistantSessionCleaner cleaner;
	@Autowired
	private SessionService sessionService;
	@Autowired
	private ApplicationEventPublisher eventPublisher;
	@Autowired
	private TransactionTemplate transactionTemplate;
	@Autowired
	private JdbcTemplate jdbcTemplate;

	/** 탈퇴가 커밋되면 그 회원의 대화와 이벤트만 지워지고, 롤백되면 남는다 */
	@Test
	void deleteOnLeaveTest() {
		createSession("-3:-7", Duration.ofDays(1));
		createSession("-3:-8", Duration.ofDays(1));
		try {
			transactionTemplate.executeWithoutResult(status -> {
				eventPublisher.publishEvent(new TripMemberLeftEvent(-3L, -7L));
				status.setRollbackOnly();
			});
			assertThat(countEvents("-3:-7")).isOne();

			transactionTemplate.executeWithoutResult(
				status -> eventPublisher.publishEvent(new TripMemberLeftEvent(-3L, -7L)));

			assertThat(sessionService.findById("-3:-7")).isNull();
			assertThat(countEvents("-3:-7")).isZero();
			assertThat(countEvents("-3:-8")).isOne();
		} finally {
			sessionService.delete("-3:-7");
			sessionService.delete("-3:-8");
		}
	}

	/** 보존 기한이 지난 대화만 지운다 */
	@Test
	@Transactional
	void deleteExpiredTest() throws InterruptedException {
		createSession("-4:-7", Duration.ofMillis(1));
		createSession("-4:-8", Duration.ofDays(1));
		Thread.sleep(10);

		cleaner.deleteExpired();

		assertThat(sessionService.findById("-4:-7")).isNull();
		assertThat(sessionService.findById("-4:-8")).isNotNull();
	}

	private void createSession(String id, Duration timeToLive) {
		sessionService.create(CreateSessionRequest.builder().id(id).timeToLive(timeToLive).build());
		sessionService.appendEvent(SessionEvent.builder()
			.id(UUID.randomUUID().toString())
			.sessionId(id)
			.message(new UserMessage("질문"))
			.build());
	}

	private int countEvents(String sessionId) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM ai_session_event WHERE session_id = ?",
			Integer.class, sessionId);
	}
}
