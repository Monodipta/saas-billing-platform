package com.billing.billing.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.billing.billing.dto.BillingDtos.UsageSummaryResponse;
import com.billing.billing.service.UsageReadService;
import com.billing.shared.security.SecurityHeaders;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/usage")
@RequiredArgsConstructor
public class UsageReadController {

    private final UsageReadService usageReadService;

    @GetMapping("/current")
    public ResponseEntity<UsageSummaryResponse> getCurrentUsage(
            @RequestHeader(SecurityHeaders.TENANT_ID) String tenantId,
            @RequestHeader(SecurityHeaders.USER_ROLE) String role,
            @RequestParam(required = false) String cycle,
            @RequestParam(required = false) String tenantIdOverride) {
        String effectiveTenantId = (tenantIdOverride != null && !tenantIdOverride.isBlank()
                && SecurityHeaders.ROLE_PLATFORM_ADMIN.equals(role))
                        ? tenantIdOverride
                        : tenantId;
        return ResponseEntity.ok(usageReadService.getCurrentUsage(effectiveTenantId, cycle));
    }
}
