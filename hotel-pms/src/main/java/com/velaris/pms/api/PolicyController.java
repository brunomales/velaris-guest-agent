package com.velaris.pms.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Serves the agent policy (policy/policy.json) to the agent.
 * One source of truth: the same file people read in the repository is what the agent enforces.
 * GET /api/policy
 */
@RestController
public class PolicyController {

    private final Path policyFile;

    public PolicyController(@Value("${hotel.policy-file}") String policyFile) {
        this.policyFile = Path.of(policyFile);
    }

    @GetMapping(value = "/api/policy", produces = MediaType.APPLICATION_JSON_VALUE)
    public String policy() {
        try {
            return Files.readString(policyFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Policy file not found: " + policyFile.toAbsolutePath(), e);
        }
    }
}
