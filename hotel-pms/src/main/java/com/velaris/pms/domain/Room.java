package com.velaris.pms.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Room {

    @Id
    private String number;      // e.g. "204" = 2nd floor, room 04
    private int floor;
    private String type;        // e.g. "DELUXE_SEA_VIEW"
    private String typeName;    // e.g. "Deluxe Sea View"
    private int maxGuests;
    private int baseRateEur;

    protected Room() {
        // required by JPA
    }

    public Room(String number, int floor, String type, String typeName, int maxGuests, int baseRateEur) {
        this.number = number;
        this.floor = floor;
        this.type = type;
        this.typeName = typeName;
        this.maxGuests = maxGuests;
        this.baseRateEur = baseRateEur;
    }

    public String getNumber() { return number; }
    public int getFloor() { return floor; }
    public String getType() { return type; }
    public String getTypeName() { return typeName; }
    public int getMaxGuests() { return maxGuests; }
    public int getBaseRateEur() { return baseRateEur; }
}
