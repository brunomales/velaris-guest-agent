package com.velaris.pms.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.velaris.pms.domain.GuestMessage;
import com.velaris.pms.repository.GuestMessageRepository;

/**
 * Guest messages that staff need to read (only items the agent passed to staff).
 * Masked before they are stored, readable until they expire, then deleted by a daily job.
 */
@Service
public class GuestMessageService {

    private static final Logger log = LoggerFactory.getLogger(GuestMessageService.class);
    private static final int MAX_LENGTH = 1000;

    /** 13 to 19 digits, optionally split by spaces or dashes: looks like a payment card number. */
    private static final Pattern CARD = Pattern.compile("\\b\\d(?:[ -]?\\d){12,18}\\b");
    /** Country code, check digits, then 11 to 30 letters or digits, optionally in groups: looks like an IBAN. */
    private static final Pattern IBAN = Pattern.compile("\\b[A-Z]{2}\\d{2}(?:[ ]?[A-Z0-9]){11,30}\\b");

    private final GuestMessageRepository messages;
    private final Clock clock;
    private final Duration retention;

    public GuestMessageService(GuestMessageRepository messages, Clock clock,
                               @Value("${hotel.guest-messages.retention-days:30}") int retentionDays) {
        this.messages = messages;
        this.clock = clock;
        this.retention = Duration.ofDays(retentionDays);
    }

    @Transactional
    public void save(Long auditEntryId, String conversationId, String text) {
        if (auditEntryId == null || text == null || text.isBlank()) {
            return;
        }
        String clean = text.strip();
        if (clean.length() > MAX_LENGTH) {
            clean = clean.substring(0, MAX_LENGTH);
        }
        Instant now = Instant.now(clock);
        messages.save(new GuestMessage(auditEntryId, conversationId, mask(clean), now, now.plus(retention)));
    }

    /** The message, if it is still kept. */
    @Transactional(readOnly = true)
    public Optional<GuestMessage> find(Long auditEntryId) {
        Instant now = Instant.now(clock);
        return messages.findByAuditEntryId(auditEntryId).filter(m -> m.getExpiresAt().isAfter(now));
    }

    /** Every night at 03:00 (hotel time zone). */
    @Scheduled(cron = "0 0 3 * * *", zone = "${hotel.timezone:Europe/Zagreb}")
    public void deleteExpiredNow() {
        long deleted = deleteExpired(Instant.now(clock));
        if (deleted > 0) {
            log.info("Deleted {} expired guest messages", deleted);
        }
    }

    @Transactional
    public long deleteExpired(Instant now) {
        return messages.deleteByExpiresAtBefore(now);
    }

    /** "4111 1111 1111 1111" -> "•••• •••• •••• 1111"; "HR1210010051863000160" -> "HR12 •••• 0160". */
    public static String mask(String text) {
        String result = replace(CARD, text, digits -> {
            String d = digits.replaceAll("\\D", "");
            return "•••• •••• •••• " + d.substring(d.length() - 4);
        });
        return replace(IBAN, result, iban -> {
            String s = iban.replace(" ", "");
            return s.substring(0, 4) + " •••• " + s.substring(s.length() - 4);
        });
    }

    private static String replace(Pattern pattern, String text, java.util.function.UnaryOperator<String> masker) {
        Matcher m = pattern.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(out, Matcher.quoteReplacement(masker.apply(m.group())));
        }
        m.appendTail(out);
        return out.toString();
    }
}
