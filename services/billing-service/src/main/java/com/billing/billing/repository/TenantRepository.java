package com.billing.billing.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.billing.entity.Tenant;

public interface TenantRepository extends JpaRepository<Tenant, String> {
}
