package com.velaris.pms.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.velaris.pms.mcp.HotelMcpTools.McpResult;
import com.velaris.pms.mcp.HotelMcpTools.RequestInfo;

/** The MCP tools follow the same rules as the Telegram agent. R005, R015 and R021 as in other tests, other kinds of requests. */
@SpringBootTest
class HotelMcpToolsTests {

    @Autowired HotelMcpTools tools;

    @Test
    void withoutTheRightLastNameNothingIsShownOrDone() {
        assertThatThrownBy(() -> tools.getMyBooking("105", null, "Smith"))
                .isInstanceOf(McpRefusal.class)
                .hasFieldOrPropertyWithValue("code", "IDENTITY_NOT_CONFIRMED");
        assertThatThrownBy(() -> tools.requestHousekeeping("105", null, "Smith", List.of("towels"), null))
                .isInstanceOf(McpRefusal.class);
    }

    @Test
    void housekeepingWithIdentityIsDoneAndIdempotent() {
        McpResult first = tools.requestHousekeeping("210", null, "Dubois", List.of("pillows"), "demo-key-1");
        McpResult again = tools.requestHousekeeping("210", null, "Dubois", List.of("pillows"), "demo-key-1");

        assertThat(first.ok()).isTrue();
        assertThat(((RequestInfo) first.data()).requestId()).isEqualTo(((RequestInfo) again.data()).requestId());
    }

    @Test
    void lateCheckoutIsRefusedByTheSameRuleAsOnTelegram() {
        assertThatThrownBy(() -> tools.requestLateCheckout("205", "Carter", "14:00", null))
                .isInstanceOf(McpRefusal.class)
                .hasFieldOrPropertyWithValue("code", "ROOM_BOOKED_ON_DEPARTURE_DAY")
                .hasMessageStartingWith("ROOM_BOOKED_ON_DEPARTURE_DAY: ");
    }

    @Test
    void serviceRequestWaitsForStaffAndItsStatusCanBeChecked() {
        McpResult created = tools.requestService("306", null, "Smith", "table_or_spa_booking",
                "Table for two at 20:00 tonight", null, null);
        Long id = ((RequestInfo) created.data()).requestId();

        McpResult status = tools.getRequestStatus(id, "Smith");

        assertThat(created.ok()).isTrue();
        assertThat(((RequestInfo) status.data()).status()).isEqualTo("PENDING_APPROVAL");
        assertThatThrownBy(() -> tools.getRequestStatus(id, "Müller"))
                .hasFieldOrPropertyWithValue("code", "REQUEST_NOT_FOUND");
    }

    @Test
    void handbookIsAvailable() {
        McpResult handbook = tools.getHotelHandbook();

        assertThat(handbook.ok()).isTrue();
        assertThat((String) handbook.data()).contains("Breakfast");
    }
}
