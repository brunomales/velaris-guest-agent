package com.velaris.pms.seed;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.velaris.pms.domain.Guest;
import com.velaris.pms.domain.Reservation;
import com.velaris.pms.domain.ReservationStatus;
import com.velaris.pms.domain.Room;
import com.velaris.pms.repository.GuestRepository;
import com.velaris.pms.repository.ReservationRepository;
import com.velaris.pms.repository.RoomRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * Loads the fictional seed data (src/main/resources/seed/*.json) into the database on startup.
 * Reservation dates in the JSON are relative ("arrivalOffsetDays"), so they are turned into
 * real dates based on today's date. This keeps the demo data current whenever the app starts.
 */
@Component
public class SeedDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedDataLoader.class);

    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RoomRepository rooms;
    private final GuestRepository guests;
    private final ReservationRepository reservations;

    public SeedDataLoader(ObjectMapper objectMapper, Clock clock, RoomRepository rooms,
                          GuestRepository guests, ReservationRepository reservations) {
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.rooms = rooms;
        this.guests = guests;
        this.reservations = reservations;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        LocalDate today = LocalDate.now(clock);

        RoomsFile roomsFile = read("seed/rooms.json", RoomsFile.class);
        for (RoomSeed r : roomsFile.rooms()) {
            rooms.save(new Room(r.number(), r.floor(), r.type(), r.typeName(), r.maxGuests(), r.baseRateEur()));
        }

        GuestsFile guestsFile = read("seed/guests.json", GuestsFile.class);
        for (GuestSeed g : guestsFile.guests()) {
            guests.save(new Guest(g.id(), g.firstName(), g.lastName(), g.email(),
                    g.country(), g.language(), g.vip(), g.notes()));
        }

        ReservationsFile reservationsFile = read("seed/reservations.json", ReservationsFile.class);
        for (ReservationSeed s : reservationsFile.reservations()) {
            LocalDate arrival = today.plusDays(s.arrivalOffsetDays());
            LocalDate departure = arrival.plusDays(s.nights());
            reservations.save(new Reservation(
                    s.id(),
                    guests.findById(s.guestId()).orElseThrow(),
                    rooms.findById(s.roomNumber()).orElseThrow(),
                    arrival,
                    departure,
                    ReservationStatus.valueOf(s.status()),
                    s.adults(),
                    s.children(),
                    s.ratePlan(),
                    s.channel(),
                    s.breakfastIncluded(),
                    s.notes()));
        }

        log.info("Seed data loaded for {}: {} rooms, {} guests, {} reservations",
                today, rooms.count(), guests.count(), reservations.count());
    }

    private <T> T read(String path, Class<T> type) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return objectMapper.readValue(in, type);
        }
    }

    // Shapes of the JSON files. "_note" and other unknown fields are ignored.

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RoomsFile(List<RoomSeed> rooms) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RoomSeed(String number, int floor, String type, String typeName, int maxGuests, int baseRateEur) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GuestsFile(List<GuestSeed> guests) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GuestSeed(String id, String firstName, String lastName, String email,
                     String country, String language, boolean vip, String notes) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ReservationsFile(List<ReservationSeed> reservations) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ReservationSeed(String id, String guestId, String roomNumber, int arrivalOffsetDays, int nights,
                           String status, int adults, int children, String ratePlan, String channel,
                           boolean breakfastIncluded, String notes) { }
}
