package com.traveltogether.member.service;

/** 탈퇴한 회원의 Apple 연결 끊기 */
public interface AppleRevocationService {

	/** 끊을 연결을 저장하고, 커밋되면 바로 한 번 시도하게 한다. 탈퇴와 같은 트랜잭션에서 부른다 */
	void createRevocation(String refreshToken);

	/** 저장된 연결 하나를 끊는다. 실패하면 남겨 두어 다음 재시도 때 다시 한다 */
	void revoke(Long revocationId);

	/** 남아 있는 연결을 모두 다시 끊어 본다 */
	void retryRevocations();
}
