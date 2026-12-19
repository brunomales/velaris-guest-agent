package com.velaris.pms.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.velaris.pms.domain.AuditEntry;

public interface AuditEntryRepository extends JpaRepository<AuditEntry, Long> {

    List<AuditEntry> findAllByOrderByIdDesc(Pageable pageable);

    /** History of one booking, newest first (staff dashboard). */
    List<AuditEntry> findTop20ByReservationIdOrderByIdDesc(String reservationId);

    List<AuditEntry> findByActionAndTimestampGreaterThanEqual(String action, Instant from);

    List<AuditEntry> findByActionInAndTimestampGreaterThanEqualOrderByIdAsc(Collection<String> actions, Instant from);
}
