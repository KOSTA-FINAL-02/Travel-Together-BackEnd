package com.traveltogether.expense.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.expense.entity.Settlement;

public interface SettlementRepository extends JpaRepository<Settlement, Long> {

}
