package com.velaris.pms.service;

/** How many rooms of one type are free. No prices on purpose (policy: rates are given by staff). */
public record RoomTypeAvailability(String type, String typeName, int maxGuests, int freeRooms) {
}
