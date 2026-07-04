package com.billing.auth.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.billing.auth.entity.Session;
import com.billing.auth.entity.User;

public interface SessionRepository extends JpaRepository<Session, UUID> {

    List<Session> findByUser(User user);
    
}
