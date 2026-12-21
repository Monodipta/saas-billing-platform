package com.billing.billing.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.billing.billing.dto.BillingDtos.CreatePlanRequest;
import com.billing.billing.dto.BillingDtos.PlanResponse;
import com.billing.billing.dto.BillingDtos.UpdatePlanRequest;
import com.billing.billing.service.PlanService;
import com.billing.shared.exception.ForbiddenTenantAccessException;
import com.billing.shared.security.SecurityHeaders;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class PlanController {

    private final PlanService planService;

    @GetMapping("/api/plans")
    public ResponseEntity<List<PlanResponse>> listPlans() {
        return ResponseEntity.ok(planService.listActivePlans());
    }

    @GetMapping("/api/plans/{id}")
    public ResponseEntity<PlanResponse> getPlan(@PathVariable UUID id) {
        return ResponseEntity.ok(planService.getPlan(id));
    }

    @PostMapping("/api/admin/plans")
    public ResponseEntity<PlanResponse> createPlan(
            @RequestHeader(SecurityHeaders.USER_ROLE) String role,
            @Valid @RequestBody CreatePlanRequest request) {
        requirePlatformAdmin(role);
        return ResponseEntity.status(HttpStatus.CREATED).body(planService.createPlan(request));
    }

    @PutMapping("/api/admin/plans/{id}")
    public ResponseEntity<PlanResponse> updatePlan(
            @PathVariable UUID id,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role,
            @Valid @RequestBody UpdatePlanRequest request) {
        requirePlatformAdmin(role);
        return ResponseEntity.ok(planService.updatePlan(id, request));
    }

    private void requirePlatformAdmin(String role) {
        if (!SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role)) {
            throw new ForbiddenTenantAccessException("Platform admin role required");
        }
    }
}
