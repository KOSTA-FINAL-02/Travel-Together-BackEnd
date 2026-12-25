package com.traveltogether.chat.entity;

import com.traveltogether.chat.enums.MessageType;
import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.Trip;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 여행방 채팅 메시지 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "message")
public class Message extends BaseEntity {

	/** 메시지 PK. 커서 조회(before_id)의 기준이다 */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "message_id")
	private Long id;

	/** 메시지가 속한 여행방 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	/** 보낸 회원. SYSTEM 메시지는 NULL */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private Member member;

	@Enumerated(EnumType.STRING)
	@Column(name = "message_type", nullable = false, length = 20)
	private MessageType messageType;

	@Column(name = "content", nullable = false)
	private String content;

	@Builder
	private Message(Trip trip, Member member, MessageType messageType, String content) {
		this.trip = trip;
		this.member = member;
		this.messageType = messageType;
		this.content = content;
	}

	/** 회원이 보낸 텍스트 메시지 */
	public static Message createText(Trip trip, Member member, String content) {
		return Message.builder().trip(trip).member(member).messageType(MessageType.TEXT).content(content).build();
	}

	/** 투표 카드 메시지. 보낸 회원은 투표를 만든 사람이고, 내용은 만들 때의 투표 제목이다 */
	public static Message createVote(Trip trip, Member member, String title) {
		return Message.builder().trip(trip).member(member).messageType(MessageType.VOTE).content(title).build();
	}

	/** 서버가 남기는 알림 메시지. 보낸 회원이 없다 */
	public static Message createSystem(Trip trip, String content) {
		return Message.builder().trip(trip).messageType(MessageType.SYSTEM).content(content).build();
	}
}
