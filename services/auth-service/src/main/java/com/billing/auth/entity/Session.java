package com.billing.auth.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name="sessions",schema="auth")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Session {
    
    @Id
    @GeneratedValue(strategy=GenerationType.UUID)
    private UUID id;

    @ManyToOne
    @JoinColumn(name="user_id",nullable=false)
    private User user;

    @ManyToOne
    @JoinColumn(name="refresh_token_id",nullable=false)
    private RefreshToken refreshToken;

    @Column(name="user_agent",nullable=true)
    private String userAgent;

    @Column(name="ip_address",nullable=true)
    private String ipAddress;

    @Column(name="last_active_at",nullable=false)
    private LocalDateTime lastActiveAt=LocalDateTime.now();

    @Column(name="created_at",nullable=false)
    private LocalDateTime createdAt=LocalDateTime.now();

}
