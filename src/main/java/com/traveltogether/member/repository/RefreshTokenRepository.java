package com.traveltogether.member.repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

/**
 * 리프레시 토큰 저장소(Redis).
 * 회원마다 Hash 하나(refresh_token:{회원id})를 두고, 토큰의 SHA-256 해시를 필드로, 만료 시각(epoch millis)을 값으로 넣는다.
 * 로그인할 때마다 필드가 하나씩 늘어 여러 기기에서 쓸 수 있고, 키를 지우면 모든 기기의 토큰이 한 번에 무효가 된다.
 * 필드별 만료(HEXPIRE)는 Redis 7.4부터라, 어느 버전에서나 되도록 만료 시각을 값에 두고 직접 비교한다.
 */
@Repository
public class RefreshTokenRepository {

	private static final String KEY_PREFIX = "refresh_token:";
	private static final int RANDOM_BYTES = 32;
	/** {회원id}.{32바이트 랜덤값의 Base64URL}. 회원id는 어느 Hash를 볼지 찾는 데 쓴다 */
	private static final Pattern TOKEN = Pattern.compile("([1-9]\\d{0,17})\\.[A-Za-z0-9_-]{43}");

	private final SecureRandom secureRandom = new SecureRandom();
	private final StringRedisTemplate redisTemplate;
	private final Duration validPeriod;

	public RefreshTokenRepository(StringRedisTemplate redisTemplate,
		@Value("${refresh-token.valid-period}") Duration validPeriod) {
		this.redisTemplate = redisTemplate;
		this.validPeriod = validPeriod;
	}

	/** 새 토큰을 만들어 저장하고 원문을 돌려준다. 원문은 서버에 남기지 않는다 */
	public String create(Long memberId) {
		byte[] random = new byte[RANDOM_BYTES];
		secureRandom.nextBytes(random);
		String token = memberId + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(random);

		String key = KEY_PREFIX + memberId;
		deleteExpired(key);
		hash().put(key, sha256(token), String.valueOf(System.currentTimeMillis() + validPeriod.toMillis()));
		// 가장 늦게 만료되는 토큰이 방금 만든 것이므로, 키는 그때 통째로 사라지면 된다
		redisTemplate.expire(key, validPeriod);
		return token;
	}

	/** 토큰에 적힌 회원 id. 형식만 보며, 유효한 토큰인지는 consume으로 확인한다 */
	public Optional<Long> findMemberId(String token) {
		Matcher matcher = TOKEN.matcher(token);
		return matcher.matches() ? Optional.of(Long.valueOf(matcher.group(1))) : Optional.empty();
	}

	/**
	 * 토큰을 지우고, 유효한 토큰이었으면 회원 id를 돌려준다.
	 * 삭제(HDEL)는 한 요청만 성공하므로 같은 토큰이 동시에 와도 하나만 통과한다.
	 */
	public Optional<Long> consume(String token) {
		Optional<Long> memberId = findMemberId(token);
		if (memberId.isEmpty()) {
			return Optional.empty();
		}
		String key = KEY_PREFIX + memberId.get();
		String field = sha256(token);
		String expiresAt = hash().get(key, field);
		if (expiresAt == null || hash().delete(key, field) == 0 || isExpired(expiresAt)) {
			return Optional.empty();
		}
		return memberId;
	}

	/** 회원의 모든 기기 토큰을 지운다 */
	public void deleteAll(Long memberId) {
		redisTemplate.delete(KEY_PREFIX + memberId);
	}

	/** 로그아웃하지 않고 버려진 토큰이 쌓이지 않게 만료된 필드를 지운다 */
	private void deleteExpired(String key) {
		Object[] expired = hash().entries(key).entrySet().stream()
			.filter(entry -> isExpired(entry.getValue()))
			.map(entry -> (Object)entry.getKey())
			.toArray();
		if (expired.length > 0) {
			hash().delete(key, expired);
		}
	}

	private boolean isExpired(String expiresAt) {
		return Long.parseLong(expiresAt) <= System.currentTimeMillis();
	}

	private HashOperations<String, String, String> hash() {
		return redisTemplate.opsForHash();
	}

	/** 랜덤값이 충분히 길어 비밀번호와 달리 솔트나 느린 해시가 필요 없다 */
	private String sha256(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException(exception);
		}
	}
}
