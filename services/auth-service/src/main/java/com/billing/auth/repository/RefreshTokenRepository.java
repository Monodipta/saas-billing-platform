package com.billing.auth.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.auth.entity.RefreshToken;
import com.billing.auth.entity.User;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    List<RefreshToken> findByUserAndIsRevokedFalse(User user);
    List<RefreshToken> findByUser(User user);
    Optional<RefreshToken> findByTokenHash(String tokenHash);
   
}
