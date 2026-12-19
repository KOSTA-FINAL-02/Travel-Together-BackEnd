package com.traveltogether.chat.service;

import java.util.List;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.trip.entity.Trip;

public interface ChatService {

	/**
	 * 텍스트 메시지 보내기. 저장하고 트랜잭션이 커밋되면 /topic/trips/{trip_id}/messages 구독자에게 보낸다.
	 * 여행의 현재 멤버가 아니면 FORBIDDEN
	 */
	GetMessageResponseDto createMessage(Long memberId, Long tripId, CreateMessageRequestDto request);

	/**
	 * 이전 메시지 조회. beforeId가 없으면 가장 최근 size개, 있으면 그보다 오래된 size개를 오래된→최신 순으로 준다.
	 * size는 1~100(아니면 INVALID_INPUT), 여행의 현재 멤버가 아니면 FORBIDDEN
	 */
	List<GetMessageResponseDto> getMessages(Long memberId, Long tripId, Long beforeId, int size);

	/**
	 * SYSTEM 메시지 남기기 (예: "OO님이 들어왔습니다"). 여행 참여·나가기·강퇴 처리에서 호출한다.
	 * 호출한 쪽 트랜잭션에 함께 묶이고, 커밋된 뒤에만 전송된다. 롤백되면 저장도 전송도 되지 않는다
	 */
	void createSystemMessage(Trip trip, String content);

	/**
	 * 나가거나 강퇴된 회원의 여행방 구독 해제. 여행 나가기·강퇴 처리에서 createSystemMessage 다음에 호출한다.
	 * 호출한 쪽 트랜잭션이 커밋된 뒤(트랜잭션 밖이면 바로) 그 회원 모든 연결의 /topic/trips/{trip_id}/ 아래 구독(채팅 등)을 지우고,
	 * /user/queue/errors로 REMOVED_FROM_TRIP(data: trip_id)을 보낸다. 연결 중이 아니면 아무 일도 하지 않는다
	 */
	void deleteSubscriptions(Long tripId, Long memberId);
}
