package com.billing.auth.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.auth.entity.PasswordResetSession;

public interface PasswordResetSessionRepository extends JpaRepository<PasswordResetSession, UUID> {
    Optional<PasswordResetSession> findBySessionTokenHash(String sessionTokenHash);
}
