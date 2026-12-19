package com.traveltogether.chat.dto.response;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.chat.entity.Message;
import com.traveltogether.chat.enums.MessageType;
import com.traveltogether.member.entity.Member;

/** 채팅 메시지. 실시간 전송과 이전 메시지 조회가 같은 형식을 쓴다. SYSTEM 메시지는 member_id·nickname이 null이다 */
public record GetMessageResponseDto(
	@JsonProperty("message_id") Long messageId,
	@JsonProperty("member_id") Long memberId,
	@JsonProperty("nickname") String nickname,
	@JsonProperty("message_type") MessageType messageType,
	@JsonProperty("content") String content,
	@JsonProperty("created_at") LocalDateTime createdAt
) {

	public static GetMessageResponseDto from(Message message) {
		Member member = message.getMember();
		return new GetMessageResponseDto(message.getId(),
			member == null ? null : member.getId(),
			member == null ? null : member.getNickname(),
			message.getMessageType(), message.getContent(), message.getCreatedAt());
	}
}
