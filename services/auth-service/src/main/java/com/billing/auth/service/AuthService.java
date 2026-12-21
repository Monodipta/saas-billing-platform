package com.billing.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.billing.auth.config.JwtProperties;
import com.billing.auth.dto.request.ForgotPasswordRequest;
import com.billing.auth.dto.request.LoginRequest;
import com.billing.auth.dto.request.LogoutRequest;
import com.billing.auth.dto.request.RefreshRequest;
import com.billing.auth.dto.request.RegisterRequest;
import com.billing.auth.dto.request.ResetPasswordRequest;
import com.billing.auth.dto.response.LoginResponse;
import com.billing.auth.dto.response.UserProfileResponse;
import com.billing.auth.entity.PasswordResetSession;
import com.billing.auth.entity.RefreshToken;
import com.billing.auth.entity.Session;
import com.billing.auth.entity.User;
import com.billing.auth.exception.UserAlreadyExistsException;
import com.billing.auth.repository.PasswordResetSessionRepository;
import com.billing.auth.repository.RefreshTokenRepository;
import com.billing.auth.repository.SessionRepository;
import com.billing.auth.repository.UserRepository;
import com.billing.shared.security.SecurityHeaders;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class AuthService {

    private static final Set<String> ALLOWED_ROLES = Set.of(
            SecurityHeaders.ROLE_PLATFORM_ADMIN,
            SecurityHeaders.ROLE_TENANT_ADMIN);

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final SessionRepository sessionRepository;
    private final JwtProperties jwtProperties;
    private final TokenBlacklistService tokenBlacklistService;
    private final PasswordResetSessionRepository passwordResetSessionRepository;
    private final EmailService emailService;

    public String register(RegisterRequest registerRequest) {
        if (!ALLOWED_ROLES.contains(registerRequest.role())) {
            throw new IllegalArgumentException(
                    "Invalid role: " + registerRequest.role() + ". Allowed values: " + ALLOWED_ROLES);
        }

        if (userRepository.findByEmail(registerRequest.email()).isPresent()) {
            throw new UserAlreadyExistsException(
                    "User with email " + registerRequest.email() + " already exists");
        }

        if (userRepository.findByUsername(registerRequest.username()).isPresent()) {
            throw new UserAlreadyExistsException(
                    "User with username " + registerRequest.username() + " already exists");
        }

        User newUser = User.builder()
                .email(registerRequest.email())
                .username(registerRequest.username())
                .passwordHash(passwordEncoder.encode(registerRequest.password()))
                .role(registerRequest.role())
                .isEmailVerified(false)
                .isActive(true)
                .tenantId(registerRequest.tenantId())
                .build();

        userRepository.save(newUser);
        return "User registered successfully";
    }

    public LoginResponse login(LoginRequest request, String deviceInfo, String ipAddress) {
        User actualUser = userRepository.findByEmail(request.email())
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()))
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), actualUser.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        String accessToken = jwtService.generateAccessToken(actualUser);
        String rawRefreshToken = UUID.randomUUID().toString();
        String hashedRefreshToken = hashToken(rawRefreshToken);

        RefreshToken refreshToken = RefreshToken.builder()
                .user(actualUser)
                .tokenHash(hashedRefreshToken)
                .deviceInfo(deviceInfo)
                .ipAddress(ipAddress)
                .expiresAt(LocalDateTime.now().plusDays(jwtProperties.getRefreshTokenExpiryDays()))
                .isRevoked(false)
                .build();

        RefreshToken savedToken = refreshTokenRepository.save(refreshToken);

        Session session = new Session();
        session.setUser(actualUser);
        session.setRefreshToken(savedToken);
        session.setUserAgent(deviceInfo);
        session.setIpAddress(ipAddress);
        session.setLastActiveAt(LocalDateTime.now());
        session.setCreatedAt(LocalDateTime.now());
        sessionRepository.save(session);

        return new LoginResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtProperties.getAccessTokenExpiryMs() / 1000);
    }

    public LoginResponse refreshToken(RefreshRequest request) {
        String hashedRefreshToken = hashToken(request.refreshToken());
        RefreshToken token = refreshTokenRepository.findByTokenHash(hashedRefreshToken)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired refresh token"));

        if (Boolean.TRUE.equals(token.getIsRevoked())
                || token.getExpiresAt().isBefore(LocalDateTime.now())
                || !Boolean.TRUE.equals(token.getUser().getIsActive())) {
            throw new BadCredentialsException("Invalid or expired refresh token");
        }

        User actualUser = token.getUser();
        String accessToken = jwtService.generateAccessToken(actualUser);

        return new LoginResponse(
                accessToken,
                request.refreshToken(),
                "Bearer",
                jwtProperties.getAccessTokenExpiryMs() / 1000);
    }

    public void logout(String authHeader, LogoutRequest request) {
        if (authHeader == null || !authHeader.startsWith(SecurityHeaders.BEARER_PREFIX)) {
            throw new BadCredentialsException("Missing or malformed Authorization header");
        }

        String token = authHeader.substring(SecurityHeaders.BEARER_PREFIX.length());
        if (!jwtService.isTokenValid(token)) {
            throw new BadCredentialsException("Invalid or expired access token");
        }

        String jti = jwtService.extractJti(token);
        Date expiration = jwtService.getExpirationDate(token);

        long ttlSeconds = (expiration.getTime() - System.currentTimeMillis()) / 1000;
        if (ttlSeconds > 0) {
            tokenBlacklistService.blacklist(jti, ttlSeconds);
        }

        String hashedRefreshToken = hashToken(request.refreshToken());
        refreshTokenRepository.findByTokenHash(hashedRefreshToken).ifPresent(rt -> {
            rt.setIsRevoked(true);
            refreshTokenRepository.save(rt);
        });
    }

    public void forgotPassword(ForgotPasswordRequest request) {
        Optional<User> userOpt = userRepository.findByEmail(request.email());
        if (userOpt.isEmpty()) {
            return; // silent to prevent email enumeration
        }

        User user = userOpt.get();
        String rawToken = UUID.randomUUID().toString();
        String sessionTokenHash = hashToken(rawToken);

        PasswordResetSession session = PasswordResetSession.builder()
                .user(user)
                .sessionTokenHash(sessionTokenHash)
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .isUsed(false)
                .build();

        passwordResetSessionRepository.save(session);
        emailService.sendPasswordResetEmail(user.getEmail(), rawToken);
    }

    public void resetPassword(ResetPasswordRequest request) {
        String sessionTokenHash = hashToken(request.resetSessionToken());

        PasswordResetSession session = passwordResetSessionRepository
                .findBySessionTokenHash(sessionTokenHash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired reset token"));

        if (Boolean.TRUE.equals(session.getIsUsed())) {
            throw new IllegalStateException("This reset link has already been used");
        }

        if (session.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("This reset link has expired");
        }

        User user = session.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);

        session.setIsUsed(true);
        passwordResetSessionRepository.save(session);

        // Revoke all active refresh tokens to force re-authentication on all devices (ADR-016)
        List<RefreshToken> activeTokens = refreshTokenRepository.findByUserAndIsRevokedFalse(user);
        for (RefreshToken activeToken : activeTokens) {
            activeToken.setIsRevoked(true);
        }
        if (!activeTokens.isEmpty()) {
            refreshTokenRepository.saveAll(activeTokens);
        }
    }

    public UserProfileResponse getCurrentUser(String userId) {
        UUID id;
        try {
            id = UUID.fromString(userId);
        } catch (IllegalArgumentException ex) {
            throw new BadCredentialsException("Invalid user identifier");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new BadCredentialsException("User not found"));

        return new UserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getTenantId(),
                user.getRole(),
                Boolean.TRUE.equals(user.getIsEmailVerified()),
                Boolean.TRUE.equals(user.getIsActive()));
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
