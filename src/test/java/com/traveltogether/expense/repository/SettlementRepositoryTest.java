package com.traveltogether.expense.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.Trip;

import jakarta.persistence.EntityManager;

/** 정산 조회 쿼리 테스트. 로컬 PostgreSQL과 .env가 필요하며, 넣은 데이터는 롤백한다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
@Transactional
class SettlementRepositoryTest {

	@Autowired
	private SettlementRepository settlementRepository;
	@Autowired
	private EntityManager entityManager;

	/** 이 여행에서 내가 보내거나 받는 정산만 지출 날짜, 지출 id 순으로 조회하고 연관 객체를 함께 가져온다 */
	@Test
	void findAllByTripIdAndMemberIdTest() {
		Member me = member("나");
		Member other = member("상대");
		Member third = member("제삼자");
		Trip trip = trip();
		Trip otherTrip = trip();
		LocalDate first = LocalDate.of(2026, 12, 1);
		LocalDate second = LocalDate.of(2026, 12, 2);

		// 날짜순 확인을 위해 늦은 날짜의 지출을 먼저 저장한다
		Settlement receiveLater = settlement(trip, me, other, second);
		Settlement send = settlement(trip, other, me, first);
		Settlement receive = settlement(trip, me, third, first);
		settlement(trip, other, third, first);
		settlement(otherTrip, other, me, first);
		entityManager.flush();
		entityManager.clear();

		List<Settlement> result = settlementRepository.findAllByTripIdAndMemberId(trip.getId(), me.getId());

		assertThat(result).extracting(Settlement::getId)
			.containsExactly(send.getId(), receive.getId(), receiveLater.getId());
		assertThat(result).allSatisfy(settlement -> {
			assertThat(Hibernate.isInitialized(settlement.getMember())).isTrue();
			assertThat(Hibernate.isInitialized(settlement.getExpense())).isTrue();
			assertThat(Hibernate.isInitialized(settlement.getExpense().getMember())).isTrue();
		});
	}

	private Member member(String nickname) {
		Member member = Member.builder().nickname(nickname).build();
		entityManager.persist(member);
		return member;
	}

	private Trip trip() {
		Trip trip = Trip.builder()
			.tripName("정산")
			.duration(1)
			.invitationCode(UUID.randomUUID().toString().substring(0, 8))
			.build();
		entityManager.persist(trip);
		return trip;
	}

	private Settlement settlement(Trip trip, Member payer, Member sender, LocalDate date) {
		Expense expense = Expense.builder().trip(trip).member(payer).amount(2000).date(date).build();
		entityManager.persist(expense);
		Settlement settlement = Settlement.builder().expense(expense).member(sender).amount(1000).build();
		entityManager.persist(settlement);
		return settlement;
	}
}
