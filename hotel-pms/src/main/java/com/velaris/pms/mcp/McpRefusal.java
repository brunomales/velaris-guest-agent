package com.velaris.pms.mcp;

/**
 * The hotel refused a tool call (identity not confirmed, a hotel rule, bad input).
 * Thrown from a tool, it becomes an MCP tool error (isError=true) whose text starts with the code,
 * for example "ROOM_BOOKED_ON_DEPARTURE_DAY: Late check-out not possible", so agents and people see a refusal,
 * not a success, and the agent can explain it to the guest.
 */
public class McpRefusal extends RuntimeException {

    private final String code;

    public McpRefusal(String code, String message) {
        super(code + ": " + message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
