package com.billing.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.frontend.base-url}")
    private String baseUrl;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:no-reply@billing-platform.local}")
    private String fromAddress;

    public void sendPasswordResetEmail(String toEmail, String rawToken) {
        String resetLink = baseUrl + "/reset-password?token=" + rawToken;

        if (!mailEnabled) {
            log.info("[MOCK EMAIL] Password reset requested for {} -> link generated (mail delivery disabled in dev)",
                    toEmail);
            return;
        }

        SimpleMailMessage simpleMailMessage = new SimpleMailMessage();
        simpleMailMessage.setTo(toEmail);
        simpleMailMessage.setSubject("Reset your password");
        simpleMailMessage.setText("Click the link below to reset your password:\n\n" + resetLink
                + "\n\nThis link expires in 15 minutes. If you didn't request this, ignore this email.");
        simpleMailMessage.setFrom(fromAddress);

        mailSender.send(simpleMailMessage);
    }
}
