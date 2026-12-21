package com.billing.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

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
import com.billing.auth.entity.Session;
import com.billing.auth.entity.User;
import com.billing.auth.exception.UserAlreadyExistsException;
import com.billing.auth.repository.PasswordResetSessionRepository;
import com.billing.auth.repository.RefreshTokenRepository;
import com.billing.auth.repository.SessionRepository;
import com.billing.auth.repository.UserRepository;
import com.billing.shared.security.SecurityHeaders;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private JwtService jwtService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private SessionRepository sessionRepository;
    @Mock
    private JwtProperties jwtProperties;
    @Mock
    private TokenBlacklistService tokenBlacklistService;
    @Mock
    private PasswordResetSessionRepository passwordResetSessionRepository;
    @Mock
    private EmailService emailService;

    @InjectMocks
    private AuthService authService;

    private User activeUser;

    @BeforeEach
    void setUp() {
        activeUser = User.builder()
                .id(UUID.randomUUID())
                .username("alice")
                .email("alice@acme.io")
                .passwordHash("hashed-pw")
                .tenantId("tenant-acme")
                .role(SecurityHeaders.ROLE_TENANT_ADMIN)
                .isEmailVerified(true)
                .isActive(true)
                .build();
    }

    @Test
    void registerCreatesNewUserWithValidRole() {
        RegisterRequest req = new RegisterRequest(
                "alice", "alice@acme.io", "Password123!", "tenant-acme", SecurityHeaders.ROLE_TENANT_ADMIN);

        when(userRepository.findByEmail("alice@acme.io")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("alice")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("Password123!")).thenReturn("encoded-pw");

        String result = authService.register(req);

        assertEquals("User registered successfully", result);
        verify(userRepository).save(any(User.class));
    }

    @Test
    void registerRejectsInvalidRole() {
        RegisterRequest req = new RegisterRequest(
                "bob", "bob@acme.io", "Password123!", "tenant-acme", "SUPER_HACKER");

        assertThrows(IllegalArgumentException.class, () -> authService.register(req));
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        RegisterRequest req = new RegisterRequest(
                "alice2", "alice@acme.io", "Password123!", "tenant-acme", SecurityHeaders.ROLE_TENANT_ADMIN);
        when(userRepository.findByEmail("alice@acme.io")).thenReturn(Optional.of(activeUser));

        assertThrows(UserAlreadyExistsException.class, () -> authService.register(req));
    }

    @Test
    void loginIssuesTokensAndPersistsRefreshTokenAndSession() {
        when(userRepository.findByEmail("alice@acme.io")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("Password123!", "hashed-pw")).thenReturn(true);
        when(jwtService.generateAccessToken(activeUser)).thenReturn("jwt-access-token");
        when(jwtProperties.getRefreshTokenExpiryDays()).thenReturn(7);
        when(jwtProperties.getAccessTokenExpiryMs()).thenReturn(900_000L);
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        LoginResponse response = authService.login(
                new LoginRequest("alice@acme.io", "Password123!"), "Chrome", "127.0.0.1");

        assertEquals("jwt-access-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(900L, response.expiresIn());
        verify(refreshTokenRepository).save(any(RefreshToken.class));
        verify(sessionRepository).save(any(Session.class));
    }

    @Test
    void loginRejectsWrongPassword() {
        when(userRepository.findByEmail("alice@acme.io")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("wrong", "hashed-pw")).thenReturn(false);

        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("alice@acme.io", "wrong"), "Chrome", "127.0.0.1"));
    }

    @Test
    void refreshTokenRejectsRevokedToken() {
        RefreshToken revoked = RefreshToken.builder()
                .user(activeUser)
                .tokenHash("ignored")
                .isRevoked(true)
                .expiresAt(LocalDateTime.now().plusDays(1))
                .build();
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(revoked));

        assertThrows(BadCredentialsException.class,
                () -> authService.refreshToken(new RefreshRequest("raw-token")));
    }

    @Test
    void logoutRejectsMalformedHeader() {
        assertThrows(BadCredentialsException.class,
                () -> authService.logout("Token abc", new LogoutRequest("raw-refresh")));
        verify(tokenBlacklistService, never()).blacklist(any(), anyLong());
    }

    @Test
    void logoutBlacklistsJtiAndRevokesRefreshToken() {
        RefreshToken stored = RefreshToken.builder()
                .user(activeUser)
                .isRevoked(false)
                .expiresAt(LocalDateTime.now().plusDays(7))
                .build();

        when(jwtService.isTokenValid("valid-jwt")).thenReturn(true);
        when(jwtService.extractJti("valid-jwt")).thenReturn("jti-1");
        when(jwtService.getExpirationDate("valid-jwt")).thenReturn(new Date(System.currentTimeMillis() + 60_000));
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(stored));

        authService.logout("Bearer valid-jwt", new LogoutRequest("raw-refresh"));

        verify(tokenBlacklistService).blacklist(eq("jti-1"), anyLong());
        assertTrue(stored.getIsRevoked());
        verify(refreshTokenRepository).save(stored);
    }

    @Test
    void forgotPasswordIsSilentWhenEmailDoesNotExist() {
        when(userRepository.findByEmail("unknown@acme.io")).thenReturn(Optional.empty());

        authService.forgotPassword(new ForgotPasswordRequest("unknown@acme.io"));

        verify(passwordResetSessionRepository, never()).save(any());
        verify(emailService, never()).sendPasswordResetEmail(any(), any());
    }

    @Test
    void resetPasswordUpdatesPasswordMarksSessionUsedAndRevokesActiveTokens() {
        PasswordResetSession resetSession = PasswordResetSession.builder()
                .user(activeUser)
                .sessionTokenHash("hash")
                .isUsed(false)
                .expiresAt(LocalDateTime.now().plusMinutes(10))
                .build();
        RefreshToken rt1 = RefreshToken.builder().user(activeUser).isRevoked(false).build();
        RefreshToken rt2 = RefreshToken.builder().user(activeUser).isRevoked(false).build();

        when(passwordResetSessionRepository.findBySessionTokenHash(any())).thenReturn(Optional.of(resetSession));
        when(passwordEncoder.encode("NewSecure123!")).thenReturn("new-hash");
        when(refreshTokenRepository.findByUserAndIsRevokedFalse(activeUser)).thenReturn(List.of(rt1, rt2));

        authService.resetPassword(new ResetPasswordRequest("raw-reset-token", "NewSecure123!"));

        assertEquals("new-hash", activeUser.getPasswordHash());
        assertTrue(resetSession.getIsUsed());
        assertTrue(rt1.getIsRevoked());
        assertTrue(rt2.getIsRevoked());
        verify(refreshTokenRepository).saveAll(List.of(rt1, rt2));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals("new-hash", userCaptor.getValue().getPasswordHash());
    }

    @Test
    void resetPasswordRejectsAlreadyUsedToken() {
        PasswordResetSession used = PasswordResetSession.builder()
                .user(activeUser)
                .isUsed(true)
                .expiresAt(LocalDateTime.now().plusMinutes(10))
                .build();
        when(passwordResetSessionRepository.findBySessionTokenHash(any())).thenReturn(Optional.of(used));

        assertThrows(IllegalStateException.class,
                () -> authService.resetPassword(new ResetPasswordRequest("used-token", "NewSecure123!")));
    }
}
