package com.traveltogether.expense.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.expense.repository.ExpenseRepository;
import com.traveltogether.expense.service.ExpenseQueryService;

import lombok.RequiredArgsConstructor;

/** 지출 조회 구현. course 도메인을 import하지 않아 course가 주입받아도 순환 참조가 생기지 않는다 */
@Service
@RequiredArgsConstructor
public class ExpenseQueryServiceImpl implements ExpenseQueryService {

	private final ExpenseRepository expenseRepository;

	/**
	 * 코스 장소에 연결된 지출이 있는지 확인
	 * 코스 장소 삭제 트랜잭션 안에서 불린다. 코스 쪽이 그 장소 행을 먼저 FOR UPDATE로 잠그므로,
	 * 확인한 뒤 삭제하기 전까지 새 지출이 그 장소에 연결될 수 없다(지출 등록·수정의 getCoursePlace가 기다림)
	 */
	@Override
	@Transactional(readOnly = true)
	public boolean existsExpenseByCoursePlaceId(Long coursePlaceId) {
		return expenseRepository.existsByCoursePlaceId(coursePlaceId);
	}
}
