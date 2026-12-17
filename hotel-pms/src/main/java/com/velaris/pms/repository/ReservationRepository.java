package com.velaris.pms.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.velaris.pms.domain.Reservation;
import com.velaris.pms.domain.ReservationStatus;

public interface ReservationRepository extends JpaRepository<Reservation, String> {

    long countByStatus(ReservationStatus status);
}
