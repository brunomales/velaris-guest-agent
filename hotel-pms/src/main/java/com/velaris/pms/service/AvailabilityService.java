package com.velaris.pms.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.velaris.pms.domain.ReservationStatus;
import com.velaris.pms.domain.Room;
import com.velaris.pms.repository.ReservationRepository;
import com.velaris.pms.repository.RoomRepository;

@Service
public class AvailabilityService {

    private final RoomRepository rooms;
    private final ReservationRepository reservations;

    public AvailabilityService(RoomRepository rooms, ReservationRepository reservations) {
        this.rooms = rooms;
        this.reservations = reservations;
    }

    /** Free rooms per room type for the nights from "from" to "to" (check-out day). */
    public List<RoomTypeAvailability> findAvailable(LocalDate from, LocalDate to, int guests) {
        Set<String> occupied = new HashSet<>(reservations.findOccupiedRoomNumbers(from, to,
                List.of(ReservationStatus.CONFIRMED, ReservationStatus.CHECKED_IN)));

        Map<String, int[]> freeByType = new LinkedHashMap<>();
        Map<String, Room> example = new LinkedHashMap<>();
        for (Room room : rooms.findAll()) {
            if (room.getMaxGuests() >= guests && !occupied.contains(room.getNumber())) {
                freeByType.computeIfAbsent(room.getType(), t -> new int[1])[0]++;
                example.putIfAbsent(room.getType(), room);
            }
        }

        List<RoomTypeAvailability> result = new ArrayList<>();
        freeByType.forEach((type, count) -> {
            Room r = example.get(type);
            result.add(new RoomTypeAvailability(type, r.getTypeName(), r.getMaxGuests(), count[0]));
        });
        return result;
    }
}
