package com.velaris.pms.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Guest {

    @Id
    private String id;          // e.g. "G001"
    private String firstName;
    private String lastName;
    private String email;
    private String country;
    private String language;
    private boolean vip;
    private String notes;

    protected Guest() {
        // required by JPA
    }

    public Guest(String id, String firstName, String lastName, String email,
                 String country, String language, boolean vip, String notes) {
        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.country = country;
        this.language = language;
        this.vip = vip;
        this.notes = notes;
    }

    public String getId() { return id; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getCountry() { return country; }
    public String getLanguage() { return language; }
    public boolean isVip() { return vip; }
    public String getNotes() { return notes; }
}
