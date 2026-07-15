package com.minisplit.repository;

import com.minisplit.entity.Settlement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SettlementRepository extends JpaRepository<Settlement, UUID> {
    List<Settlement> findByGroupId(UUID groupId);
    List<Settlement> findByGroupIdOrderByCreatedAtDesc(UUID groupId);
}
