package com.velaris.pms.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.velaris.pms.domain.Room;

public interface RoomRepository extends JpaRepository<Room, String> {
}
