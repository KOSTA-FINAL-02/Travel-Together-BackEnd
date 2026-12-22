package com.traveltogether.member.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest;
import org.springframework.data.redis.core.StringRedisTemplate;

/** 리프레시 토큰 저장소 테스트. 로컬 Redis가 필요하며, 넣은 데이터는 지운다 */
@DataRedisTest
class RefreshTokenRepositoryTest {

	/** 실제 회원과 겹치지 않는 id */
	private static final Long MEMBER_ID = 999_999_999_999_999_999L;
	private static final String KEY = "refresh_token:" + MEMBER_ID;

	@Autowired
	private StringRedisTemplate redisTemplate;
	private RefreshTokenRepository repository;

	@BeforeEach
	void setUp() {
		repository = new RefreshTokenRepository(redisTemplate, Duration.ofDays(14));
	}

	@AfterEach
	void tearDown() {
		redisTemplate.delete(KEY);
	}

	/** 원문은 저장하지 않고, 키는 14일 뒤 만료된다 */
	@Test
	void createTest() {
		String token = repository.create(MEMBER_ID);

		Map<Object, Object> stored = redisTemplate.opsForHash().entries(KEY);
		assertThat(stored).hasSize(1);
		assertThat(stored.toString()).doesNotContain(token.substring(token.indexOf('.') + 1));
		assertThat(redisTemplate.getExpire(KEY)).isBetween(14 * 86400L - 60, 14 * 86400L);
	}

	/** 한 번만 쓸 수 있고, 다른 기기의 토큰은 그대로다 */
	@Test
	void consumeTest() {
		String phone = repository.create(MEMBER_ID);
		String tablet = repository.create(MEMBER_ID);

		assertThat(repository.consume(phone)).contains(MEMBER_ID);
		assertThat(repository.consume(phone)).isEmpty();
		assertThat(repository.consume(tablet)).contains(MEMBER_ID);
	}

	/** 같은 토큰이 동시에 와도 하나만 성공한다 */
	@Test
	void consumeConcurrentlyTest() {
		String token = repository.create(MEMBER_ID);

		List<Boolean> results = IntStream.range(0, 50).parallel()
			.mapToObj(i -> repository.consume(token).isPresent()).toList();

		assertThat(results).containsOnlyOnce(true);
	}

	/** 형식이 다르거나 저장된 적 없는 토큰은 거절한다 */
	@Test
	void consumeInvalidTokenTest() {
		repository.create(MEMBER_ID);

		assertThat(repository.consume("wrong")).isEmpty();
		assertThat(repository.consume(MEMBER_ID + "." + "A".repeat(43))).isEmpty();
	}

	/** 만료 시각이 지난 토큰은 거절하고, 다음 토큰을 만들 때 지운다 */
	@Test
	void consumeExpiredTokenTest() {
		String token = repository.create(MEMBER_ID);
		expireAll();
		assertThat(repository.consume(token)).isEmpty();

		repository.create(MEMBER_ID);
		expireAll();
		repository.create(MEMBER_ID);
		assertThat(redisTemplate.opsForHash().size(KEY)).isEqualTo(1);
	}

	/** 모든 기기의 토큰을 지운다 */
	@Test
	void deleteAllTest() {
		String phone = repository.create(MEMBER_ID);
		String tablet = repository.create(MEMBER_ID);

		repository.deleteAll(MEMBER_ID);

		assertThat(repository.consume(phone)).isEmpty();
		assertThat(repository.consume(tablet)).isEmpty();
	}

	/** 저장된 토큰의 만료 시각을 모두 과거로 바꾼다 */
	private void expireAll() {
		redisTemplate.opsForHash().keys(KEY).forEach(field -> redisTemplate.opsForHash().put(KEY, field, "1"));
	}
}
