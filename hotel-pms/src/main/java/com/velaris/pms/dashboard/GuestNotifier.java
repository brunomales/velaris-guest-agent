package com.velaris.pms.dashboard;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.velaris.pms.domain.GuestRequest;
import com.velaris.pms.domain.RequestStatus;
import com.velaris.pms.domain.RequestType;

import tools.jackson.databind.ObjectMapper;

/**
 * Tells the guest about a staff decision made on the dashboard.
 * The hotel system does not talk to Telegram itself: it calls a protected n8n webhook,
 * and n8n sends the message (one place that knows the Telegram bot).
 * Decisions made with the Telegram buttons are announced by n8n directly, not through here.
 */
@Service
public class GuestNotifier {

    private static final Logger log = LoggerFactory.getLogger(GuestNotifier.class);
    private static final int MAX_NOTE_LENGTH = 500;

    private final String url;
    private final String key;
    private final ObjectMapper mapper;
    // HTTP/1.1 on purpose: by default Java first tries to upgrade a plain http:// connection to HTTP/2,
    // which n8n's web server answers by closing the connection ("http1_0 content, bytes received: 0").
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public GuestNotifier(@Value("${hotel.notify.url:}") String url,
                         @Value("${hotel.notify.key:}") String key,
                         ObjectMapper mapper) {
        this.url = url;
        this.key = key;
        this.mapper = mapper;
    }

    /** The message for the guest, or null if this kind of request has no guest message. */
    public static String decisionText(GuestRequest q, String note) {
        if (q.getType() != RequestType.LATE_CHECKOUT) {
            return withNote(otherDecisionText(q), note);
        }
        if (q.getRequestedCheckoutTime() == null) {
            return null;
        }
        LocalTime time = q.getRequestedCheckoutTime();
        String text;
        if (q.getStatus() == RequestStatus.APPROVED) {
            String price = time.isAfter(LocalTime.of(14, 0)) ? "50% of the room rate" : "EUR 50";
            text = "Good news: your late check-out until " + time + " is confirmed. The fee (" + price
                    + ") will be added to your bill.";
        } else if (q.getStatus() == RequestStatus.REJECTED) {
            text = "I'm sorry, reception couldn't approve a late check-out this time. "
                    + "You're welcome to leave your luggage at reception free of charge.";
        } else {
            return null;
        }
        return withNote(text, note);
    }

    /** Names of the other approval requests, as the guest would say them. */
    static String label(RequestType type) {
        return switch (type) {
            case PET -> "dog registration";
            case EARLY_CHECKIN -> "early check-in";
            case AIRPORT_TRANSFER -> "airport transfer";
            case TABLE_OR_SPA_BOOKING -> "table or spa booking";
            default -> "request";
        };
    }

    private static String otherDecisionText(GuestRequest q) {
        if (q.getStatus() == RequestStatus.APPROVED) {
            return "Good news: reception has confirmed your " + label(q.getType()) + ".";
        }
        if (q.getStatus() == RequestStatus.REJECTED) {
            return "I'm sorry, reception couldn't confirm your " + label(q.getType())
                    + " this time. A colleague will gladly help you find another option (dial 9 from your room).";
        }
        return null;
    }

    private static String withNote(String text, String note) {
        if (text == null || note == null || note.isBlank()) {
            return text;
        }
        String clean = note.strip();
        return text + "\nNote from reception: " + (clean.length() > MAX_NOTE_LENGTH ? clean.substring(0, MAX_NOTE_LENGTH) : clean);
    }

    /**
     * Hands the message to n8n. Never throws: the staff decision is already saved,
     * so a failed message is reported to the dashboard instead of undoing the decision.
     */
    public boolean send(String conversationId, String text) {
        if (text == null || url.isBlank() || key.isBlank()
                || conversationId == null || !conversationId.startsWith("tg-")) {
            return false;
        }
        try {
            String body = mapper.writeValueAsString(Map.of("conversationId", conversationId, "text", text));
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .header("X-Notify-Key", key)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status / 100 != 2) {
                log.warn("Guest notification was not accepted by n8n (HTTP {})", status);
                return false;
            }
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (IOException | RuntimeException e) {
            log.warn("Guest notification failed: {}", e.getMessage());
            return false;
        }
    }
}
