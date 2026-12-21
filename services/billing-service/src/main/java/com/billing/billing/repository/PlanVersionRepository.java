package com.billing.billing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.billing.entity.PlanVersion;

public interface PlanVersionRepository extends JpaRepository<PlanVersion, UUID> {
    Optional<PlanVersion> findByPlanIdAndVersion(UUID planId, Integer version);
    List<PlanVersion> findByPlanIdOrderByVersionDesc(UUID planId);
}
