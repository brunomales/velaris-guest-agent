package com.velaris.pms.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.velaris.pms.api.AuditController;
import com.velaris.pms.api.AuditController.AgentDecision;
import com.velaris.pms.domain.AuditEntry;
import com.velaris.pms.domain.GuestMessage;
import com.velaris.pms.repository.AuditEntryRepository;
import com.velaris.pms.repository.GuestMessageRepository;

import org.springframework.data.domain.PageRequest;

/** Guest messages for staff: masked, kept only when staff were alerted, deleted after expiry. */
@SpringBootTest
class GuestMessageTests {

    @Autowired AuditController auditController;
    @Autowired AuditEntryRepository auditEntries;
    @Autowired GuestMessageService guestMessages;
    @Autowired GuestMessageRepository messageRepository;

    private AuditEntry newestEntry() {
        return auditEntries.findAllByOrderByIdDesc(PageRequest.of(0, 1)).get(0);
    }

    @Test
    void cardAndIbanNumbersAreMasked() {
        String masked = GuestMessageService.mask(
                "Charge 4111 1111 1111 1234 or send it to HR1210010051863000160, room 204, tel 0912345678");

        assertThat(masked)
                .contains("•••• •••• •••• 1234")
                .doesNotContain("4111 1111")
                .contains("HR12 •••• 0160")
                .doesNotContain("1001005186")
                .contains("room 204")
                .contains("0912345678");
    }

    @Test
    void messageIsKeptOnlyWhenStaffWereAlerted() {
        auditController.agentDecision(new AgentDecision("tg-777", "R004", "human_requested", "human_requested",
                "ESCALATE", "ESCALATE", false, true, false, "Please call me, my card 4111111111111234 was charged twice"));
        Long alerted = newestEntry().getId();

        auditController.agentDecision(new AgentDecision("tg-777", null, "hotel_question", "answer_from_handbook",
                "AUTO", "ANSWER_HANDBOOK", false, false, false, "What time is breakfast?"));
        Long notAlerted = newestEntry().getId();

        assertThat(guestMessages.find(alerted)).get().extracting(GuestMessage::getText)
                .asString().contains("•••• •••• •••• 1234").doesNotContain("4111111111111234");
        assertThat(guestMessages.find(notAlerted)).isEmpty();
    }

    @Test
    void expiredMessagesAreDeleted() {
        auditController.agentDecision(new AgentDecision("tg-778", null, "complaint", "complaint",
                "ESCALATE", "ESCALATE", false, true, false, "The room is cold"));
        Long id = newestEntry().getId();

        guestMessages.deleteExpired(Instant.now().plus(Duration.ofDays(31)));

        assertThat(messageRepository.findByAuditEntryId(id)).isEmpty();
    }
}
