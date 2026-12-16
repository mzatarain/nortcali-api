package com.nortcali.api.repository;

import com.nortcali.api.entity.SuperadminSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SuperadminSessionRepository extends JpaRepository<SuperadminSession, Long> {

    Optional<SuperadminSession> findByTokenHashAndIsActiveTrue(String tokenHash);
}
