package com.velaris.pms.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.velaris.pms.domain.Reservation;
import com.velaris.pms.domain.ReservationStatus;

public interface ReservationRepository extends JpaRepository<Reservation, String> {

    long countByStatus(ReservationStatus status);

    List<Reservation> findByStatus(ReservationStatus status);

    /** The reservation of the guest currently staying in a room (status CHECKED_IN). */
    Optional<Reservation> findFirstByRoom_NumberAndStatus(String roomNumber, ReservationStatus status);

    /** Is anybody arriving in this room on the given day? */
    boolean existsByRoom_NumberAndArrivalDateAndStatusIn(String roomNumber, LocalDate arrivalDate,
                                                         Collection<ReservationStatus> statuses);

    /**
     * Rooms that are occupied for at least one night between "from" (inclusive) and "to" (exclusive).
     * Two stays overlap when one starts before the other ends.
     */
    @Query("""
            select distinct r.room.number from Reservation r
            where r.status in :statuses
              and r.arrivalDate < :to
              and r.departureDate > :from
            """)
    List<String> findOccupiedRoomNumbers(@Param("from") LocalDate from,
                                         @Param("to") LocalDate to,
                                         @Param("statuses") Collection<ReservationStatus> statuses);
}
