package com.billing.auth.service;

import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.billing.auth.dto.request.LoginRequest;
import com.billing.auth.dto.request.RegisterRequest;
import com.billing.auth.entity.User;
import com.billing.auth.repository.UserRepository;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    public String register(RegisterRequest registerRequest) {

        Optional<User> user = userRepository.findByEmail(registerRequest.email());
        if (user.isPresent()) {
            throw new RuntimeException("User with email " + registerRequest.email() + " already exists");
        }

        Optional<User> userName = userRepository.findByUsername(registerRequest.username());
        if (userName.isPresent()) {
            throw new RuntimeException("User with username " + registerRequest.username() + " already exists");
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

    public String login(LoginRequest request) {

        String accessToken;
        Optional<User> user = userRepository.findByEmail(request.email());
        if (user.isEmpty() || !user.get().getIsActive()) {
            throw new RuntimeException("User not found or not active");
        }

        // verify password
        boolean verifyPassword = passwordEncoder.matches(request.password(), user.get().getPasswordHash());
        if (!verifyPassword) {
            throw new RuntimeException("Password not match");
        } else {
            User actualUser = user.get();
            accessToken = jwtService.generateAccessToken(actualUser);
        }

        return accessToken;
    }
}
