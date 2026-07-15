package com.minisplit.repository;

import com.minisplit.entity.Expense;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {
    Page<Expense> findByGroupIdOrderByCreatedAtDesc(UUID groupId, Pageable pageable);
    List<Expense> findByGroupId(UUID groupId);
}
