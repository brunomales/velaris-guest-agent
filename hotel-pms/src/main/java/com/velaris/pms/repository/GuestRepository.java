package com.velaris.pms.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.velaris.pms.domain.Guest;

public interface GuestRepository extends JpaRepository<Guest, String> {
}
