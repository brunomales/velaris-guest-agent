package com.velaris.pms.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.domain.RequestStatus;
import com.velaris.pms.domain.RequestType;

public interface GuestRequestRepository extends JpaRepository<GuestRequest, Long> {

    Optional<GuestRequest> findByIdempotencyKey(String idempotencyKey);

    boolean existsByReservation_IdAndTypeAndStatus(String reservationId, RequestType type, RequestStatus status);

    List<GuestRequest> findByStatusOrderByCreatedAtAsc(RequestStatus status);

    List<GuestRequest> findAllByOrderByCreatedAtDesc();
}
