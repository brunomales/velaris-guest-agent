package com.velaris.pms.domain;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class Reservation {

    public static final LocalTime STANDARD_CHECKOUT = LocalTime.of(11, 0);

    @Id
    private String id;          // e.g. "R001"

    @ManyToOne(optional = false)
    private Guest guest;

    @ManyToOne(optional = false)
    private Room room;

    private LocalDate arrivalDate;
    private LocalDate departureDate;

    @Enumerated(EnumType.STRING)
    private ReservationStatus status;

    private int adults;
    private int children;
    private String ratePlan;    // FLEX or NONREF
    private String channel;     // DIRECT, OTA or TRAVEL_AGENT
    private boolean breakfastIncluded;
    private LocalTime checkoutTime = STANDARD_CHECKOUT;
    private String notes;

    protected Reservation() {
        // required by JPA
    }

    public Reservation(String id, Guest guest, Room room, LocalDate arrivalDate, LocalDate departureDate,
                       ReservationStatus status, int adults, int children, String ratePlan,
                       String channel, boolean breakfastIncluded, String notes) {
        this.id = id;
        this.guest = guest;
        this.room = room;
        this.arrivalDate = arrivalDate;
        this.departureDate = departureDate;
        this.status = status;
        this.adults = adults;
        this.children = children;
        this.ratePlan = ratePlan;
        this.channel = channel;
        this.breakfastIncluded = breakfastIncluded;
        this.notes = notes;
    }

    public String getId() { return id; }
    public Guest getGuest() { return guest; }
    public Room getRoom() { return room; }
    public LocalDate getArrivalDate() { return arrivalDate; }
    public LocalDate getDepartureDate() { return departureDate; }
    public ReservationStatus getStatus() { return status; }
    public int getAdults() { return adults; }
    public int getChildren() { return children; }
    public String getRatePlan() { return ratePlan; }
    public String getChannel() { return channel; }
    public boolean isBreakfastIncluded() { return breakfastIncluded; }
    public LocalTime getCheckoutTime() { return checkoutTime; }
    public String getNotes() { return notes; }

    /** Used only when staff approve a late check-out request. */
    public void changeCheckoutTime(LocalTime newCheckoutTime) {
        this.checkoutTime = newCheckoutTime;
    }
}
