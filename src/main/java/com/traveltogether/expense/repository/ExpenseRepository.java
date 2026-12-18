package com.traveltogether.expense.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.expense.entity.Expense;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

}
