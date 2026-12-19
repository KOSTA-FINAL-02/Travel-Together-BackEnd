package com.traveltogether.chat.repository;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.chat.entity.Message;

public interface MessageRepository extends JpaRepository<Message, Long> {

	/** 여행방의 가장 최근 메시지부터 limit개. 보낸 회원을 함께 불러온다 */
	@EntityGraph(attributePaths = "member")
	List<Message> findByTripIdOrderByIdDesc(Long tripId, Limit limit);

	/** 여행방에서 beforeId보다 오래된 메시지를 최근 것부터 limit개 */
	@EntityGraph(attributePaths = "member")
	List<Message> findByTripIdAndIdLessThanOrderByIdDesc(Long tripId, Long beforeId, Limit limit);
}
