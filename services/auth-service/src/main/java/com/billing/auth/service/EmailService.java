package com.billing.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.frontend.base-url}")
    private String baseUrl;

    public void sendPasswordResetEmail(String toEmail, String rawToken) {

        String resetLink = baseUrl + "/reset-password?token=" + rawToken;
        SimpleMailMessage simpleMailMessage = new SimpleMailMessage();
        simpleMailMessage.setTo(toEmail);
        simpleMailMessage.setSubject("Reset your password");
        simpleMailMessage.setText("Click the link below to reset your password:\n\n" + resetLink
                + "\n\nThis link expires in 15 minutes. If you didn't request this, ignore this email.");
        simpleMailMessage.setFrom("maitymonodipto@gmail.com");

        mailSender.send(simpleMailMessage);

    }
}
