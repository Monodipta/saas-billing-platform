package com.billing.billing.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.billing.billing.dto.BillingDtos.CreatePlanRequest;
import com.billing.billing.dto.BillingDtos.PlanResponse;
import com.billing.billing.dto.BillingDtos.UpdatePlanRequest;
import com.billing.billing.entity.Plan;
import com.billing.billing.entity.PlanVersion;
import com.billing.billing.repository.PlanRepository;
import com.billing.billing.repository.PlanVersionRepository;
import com.billing.shared.exception.ConflictException;
import com.billing.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class PlanService {

    private final PlanRepository planRepository;
    private final PlanVersionRepository planVersionRepository;

    @Transactional(readOnly = true)
    public List<PlanResponse> listActivePlans() {
        return planRepository.findByIsActiveTrueOrderByCreatedAtAsc().stream()
                .map(plan -> {
                    PlanVersion pv = getPlanVersion(plan.getId(), plan.getCurrentVersion());
                    return toResponse(plan, pv);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public PlanResponse getPlan(UUID planId) {
        Plan plan = planRepository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planId));
        PlanVersion pv = getPlanVersion(plan.getId(), plan.getCurrentVersion());
        return toResponse(plan, pv);
    }

    @Transactional(readOnly = true)
    public PlanVersion getPlanVersion(UUID planId, int version) {
        return planVersionRepository.findByPlanIdAndVersion(planId, version)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Plan version not found for plan " + planId + " v" + version));
    }

    public PlanResponse createPlan(CreatePlanRequest request) {
        String normalizedCode = request.code().trim().toUpperCase();
        if (planRepository.findByCode(normalizedCode).isPresent()) {
            throw new ConflictException("Plan with code " + normalizedCode + " already exists");
        }

        Plan plan = Plan.builder()
                .code(normalizedCode)
                .name(request.name().trim())
                .description(request.description())
                .currentVersion(1)
                .isActive(true)
                .build();
        Plan savedPlan = planRepository.save(plan);

        PlanVersion version = PlanVersion.builder()
                .plan(savedPlan)
                .version(1)
                .priceCents(request.priceCents())
                .billingInterval(request.billingInterval())
                .includedApiCalls(request.includedApiCalls())
                .apiCallOverageCentsPer1k(request.apiCallOverageCentsPer1k())
                .includedStorageGb(request.includedStorageGb())
                .storageOverageCentsPerGb(request.storageOverageCentsPerGb())
                .includedSeats(request.includedSeats())
                .effectiveFrom(LocalDateTime.now())
                .build();
        PlanVersion savedVersion = planVersionRepository.save(version);

        return toResponse(savedPlan, savedVersion);
    }

    /**
     * Immutable versioning (FR2): updating a plan creates a new PlanVersion row
     * so existing subscribers stay locked to their subscribed version until renewal.
     */
    public PlanResponse updatePlan(UUID planId, UpdatePlanRequest request) {
        Plan plan = planRepository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan not found: " + planId));

        int nextVersion = plan.getCurrentVersion() + 1;
        if (request.name() != null && !request.name().isBlank()) {
            plan.setName(request.name().trim());
        }
        if (request.description() != null) {
            plan.setDescription(request.description());
        }
        plan.setCurrentVersion(nextVersion);
        plan.setUpdatedAt(LocalDateTime.now());
        Plan savedPlan = planRepository.save(plan);

        PlanVersion newVersion = PlanVersion.builder()
                .plan(savedPlan)
                .version(nextVersion)
                .priceCents(request.priceCents())
                .billingInterval(request.billingInterval())
                .includedApiCalls(request.includedApiCalls())
                .apiCallOverageCentsPer1k(request.apiCallOverageCentsPer1k())
                .includedStorageGb(request.includedStorageGb())
                .storageOverageCentsPerGb(request.storageOverageCentsPerGb())
                .includedSeats(request.includedSeats())
                .effectiveFrom(LocalDateTime.now())
                .build();
        PlanVersion savedVersion = planVersionRepository.save(newVersion);

        return toResponse(savedPlan, savedVersion);
    }

    private PlanResponse toResponse(Plan plan, PlanVersion pv) {
        return new PlanResponse(
                plan.getId(),
                plan.getCode(),
                plan.getName(),
                plan.getDescription(),
                plan.getCurrentVersion(),
                Boolean.TRUE.equals(plan.getIsActive()),
                pv.getPriceCents(),
                pv.getBillingInterval(),
                pv.getIncludedApiCalls(),
                pv.getApiCallOverageCentsPer1k(),
                pv.getIncludedStorageGb(),
                pv.getStorageOverageCentsPerGb(),
                pv.getIncludedSeats(),
                pv.getEffectiveFrom());
    }
}
