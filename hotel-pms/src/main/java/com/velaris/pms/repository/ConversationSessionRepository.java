package com.velaris.pms.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.velaris.pms.domain.ConversationSession;

public interface ConversationSessionRepository extends JpaRepository<ConversationSession, String> {
}
