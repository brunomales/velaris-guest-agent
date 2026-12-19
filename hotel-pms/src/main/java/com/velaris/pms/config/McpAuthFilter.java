package com.velaris.pms.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The MCP endpoint (/mcp) lets any agent call hotel tools, so it is never open:
 * every call needs "Authorization: Bearer <MCP_KEY>". Requests from web pages of other sites are refused
 * (Origin check against DNS rebinding). Without a key configured, the MCP endpoint is switched off.
 */
@Component
public class McpAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(McpAuthFilter.class);

    private final byte[] expected;

    public McpAuthFilter(@Value("${hotel.mcp.key:}") String key) {
        this.expected = key.getBytes(StandardCharsets.UTF_8);
        if (key.isBlank()) {
            log.warn("hotel.mcp.key is not set: the MCP endpoint /mcp refuses every call");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/mcp");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String origin = request.getHeader("Origin");
        if (origin != null && !origin.matches("^https?://(localhost|127\\.0\\.0\\.1)(:\\d+)?$")) {
            refuse(response, HttpServletResponse.SC_FORBIDDEN, "ORIGIN_NOT_ALLOWED");
            return;
        }
        String header = request.getHeader("Authorization");
        byte[] sent = header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)
                ? header.substring(7).trim().getBytes(StandardCharsets.UTF_8) : new byte[0];
        if (expected.length == 0 || !MessageDigest.isEqual(expected, sent)) {
            refuse(response, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED");
            return;
        }
        chain.doFilter(request, response);
    }

    private static void refuse(HttpServletResponse response, int status, String code) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\":\"" + code + "\"}");
    }
}
