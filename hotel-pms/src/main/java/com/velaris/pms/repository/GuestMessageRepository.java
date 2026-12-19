package com.velaris.pms.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.velaris.pms.domain.GuestMessage;

public interface GuestMessageRepository extends JpaRepository<GuestMessage, Long> {

    Optional<GuestMessage> findByAuditEntryId(Long auditEntryId);

    long deleteByExpiresAtBefore(Instant moment);
}
