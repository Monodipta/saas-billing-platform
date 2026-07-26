package com.billing.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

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
import com.billing.auth.entity.PasswordResetSession;
import com.billing.auth.entity.RefreshToken;
import com.billing.auth.entity.User;
import com.billing.auth.repository.PasswordResetSessionRepository;
import com.billing.auth.repository.RefreshTokenRepository;
import com.billing.auth.repository.UserRepository;

import com.billing.auth.exception.UserAlreadyExistsException;
import org.springframework.security.authentication.BadCredentialsException;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties jwtProperties;
    private final TokenBlacklistService tokenBlacklistService;
    private final PasswordResetSessionRepository passwordResetSessionRepository;
    private final EmailService emailService;

    public String register(RegisterRequest registerRequest) {

        Optional<User> user = userRepository.findByEmail(registerRequest.email());
        if (user.isPresent()) {
            throw new UserAlreadyExistsException("User with email " + registerRequest.email() + " already exists");
        }

        Optional<User> userName = userRepository.findByUsername(registerRequest.username());
        if (userName.isPresent()) {
            throw new UserAlreadyExistsException("User with username " + registerRequest.username() + " already exists");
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
        return "User register successfully";
    }

    public LoginResponse login(LoginRequest request, String deviceInfo, String ipAddress) {

        String accessToken;
        String rawRefreshToken;
        Optional<User> user = userRepository.findByEmail(request.email());
        if (user.isEmpty() || !user.get().getIsActive()) {
            throw new BadCredentialsException("Invalid email or password");
        }

        // verify password
        boolean verifyPassword = passwordEncoder.matches(request.password(), user.get().getPasswordHash());
        if (!verifyPassword) {
            throw new BadCredentialsException("Invalid email or password");
        } else {
            User actualUser = user.get();
            accessToken = jwtService.generateAccessToken(actualUser);
            rawRefreshToken = UUID.randomUUID().toString();
            String hashRefreshedToken = hashToken(rawRefreshToken);

            RefreshToken refreshToken = RefreshToken.builder()
                    .user(actualUser)
                    .tokenHash(hashRefreshedToken)
                    .deviceInfo(deviceInfo)
                    .ipAddress(ipAddress)
                    .expiresAt(LocalDateTime.now().plusDays(jwtProperties.getRefreshTokenExpiryDays()))
                    .isRevoked(false)
                    .build();

            refreshTokenRepository.save(refreshToken);

        }

        return new LoginResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtProperties.getAccessTokenExpiryMs() / 1000);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            String hashString = Base64.getEncoder().encodeToString(hashBytes);
            return hashString;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    public LoginResponse refreshToken(RefreshRequest request) {
        String hashedRefreshToken = hashToken(request.refreshToken());
        Optional<RefreshToken> token = refreshTokenRepository.findByTokenHash(hashedRefreshToken);
        if (token.isEmpty() || token.get().getIsRevoked() || token.get().getExpiresAt().isBefore(LocalDateTime.now())
                || !token.get().getUser().getIsActive()) {
            throw new BadCredentialsException("Invalid or expired refresh token");
        }
        User actualUser = token.get().getUser();
        String accessToken = jwtService.generateAccessToken(actualUser);

        return new LoginResponse(
                accessToken,
                request.refreshToken(),
                "Bearer",
                jwtProperties.getAccessTokenExpiryMs() / 1000);

    }

    public void logout(String authHeader, LogoutRequest request) {
        String token = authHeader.substring(7); // strip "Bearer "

        String jti = jwtService.extractJti(token);
        Date expiration = jwtService.getExpirationDate(token);

        long ttlSeconds = (expiration.getTime() - System.currentTimeMillis()) / 1000;

        if (ttlSeconds > 0) {
            tokenBlacklistService.blacklist(jti, ttlSeconds);
        }

        // After the Redis blacklist block:
        String hashedRefreshToken = hashToken(request.refreshToken());
        refreshTokenRepository.findByTokenHash(hashedRefreshToken).ifPresent(rt -> {
            rt.setIsRevoked(true);
            refreshTokenRepository.save(rt);
        });

    }

    public void forgotPassword(ForgotPasswordRequest request) {
        Optional<User> userOpt = userRepository.findByEmail(request.email());

        if (userOpt.isEmpty()) {
            return; // silent — don't reveal whether the email exists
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

        if (session.getIsUsed()) {
            throw new IllegalStateException("This reset link has already been used");
        }

        if (session.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("This reset link has expired");
        }

        User user = session.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        session.setIsUsed(true);
        passwordResetSessionRepository.save(session);

    }

}
