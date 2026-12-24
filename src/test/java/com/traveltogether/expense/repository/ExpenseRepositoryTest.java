package com.traveltogether.expense.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.expense.entity.Expense;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.Trip;

import jakarta.persistence.EntityManager;

/** 지출 조회 쿼리 테스트. 로컬 PostgreSQL과 .env가 필요하며, 넣은 데이터는 롤백한다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
@Transactional
class ExpenseRepositoryTest {

	@Autowired
	private ExpenseRepository expenseRepository;
	@Autowired
	private EntityManager entityManager;

	/** 이 여행에서 내가 결제한 금액만 더하고, 지출이 없으면 null이 아니라 0이다 */
	@Test
	void sumAmountByTripIdAndMemberIdTest() {
		Member me = member("나");
		Member other = member("상대");
		Trip trip = trip();
		Trip emptyTrip = trip();
		expense(trip, me, 3000);
		expense(trip, me, 2000);
		expense(trip, other, 7000);
		expense(trip(), me, 9000);

		assertThat(expenseRepository.sumAmountByTripIdAndMemberId(trip.getId(), me.getId())).isEqualTo(5000L);
		assertThat(expenseRepository.sumAmountByTripIdAndMemberId(emptyTrip.getId(), me.getId())).isZero();
	}

	/** 다른 여행의 지출 id로는 조회되지 않는다 */
	@Test
	void findByIdAndTripIdForUpdateTest() {
		Trip trip = trip();
		Expense expense = expense(trip, member("나"), 3000);

		assertThat(expenseRepository.findByIdAndTripIdForUpdate(expense.getId(), trip.getId())).contains(expense);
		assertThat(expenseRepository.findByIdAndTripIdForUpdate(expense.getId(), trip().getId())).isEmpty();
	}

	private Member member(String nickname) {
		Member member = Member.builder().nickname(nickname).build();
		entityManager.persist(member);
		return member;
	}

	private Trip trip() {
		Trip trip = Trip.builder()
			.tripName("지출")
			.duration(1)
			.invitationCode(UUID.randomUUID().toString().substring(0, 8))
			.build();
		entityManager.persist(trip);
		return trip;
	}

	private Expense expense(Trip trip, Member payer, int amount) {
		Expense expense = Expense.builder().trip(trip).member(payer).title("라면").amount(amount)
			.date(LocalDate.of(2026, 12, 1)).build();
		entityManager.persist(expense);
		return expense;
	}
}
