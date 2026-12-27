package com.traveltogether.member.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * apple.* 설정. clientId는 iOS 앱의 번들 ID이고, privateKey는 .p8 파일의 BEGIN·END 줄을 뺀 내용을 한 줄로 이은 값이다
 */
@ConfigurationProperties("apple")
public record AppleProperties(String baseUrl, String clientId, String teamId, String keyId, String privateKey) {

	/** 비밀 키가 로그에 남지 않게 한다 */
	@Override
	public String toString() {
		return "AppleProperties[clientId=" + clientId + "]";
	}
}
