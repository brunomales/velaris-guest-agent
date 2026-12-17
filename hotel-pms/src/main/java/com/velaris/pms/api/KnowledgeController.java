package com.velaris.pms.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Serves the hotel handbook (knowledge-base/*.md) to the agent as one text.
 * The files are read from disk on every call, so an edited handbook is used immediately.
 * GET /api/knowledge
 */
@RestController
public class KnowledgeController {

    private final Path knowledgeDir;

    public KnowledgeController(@Value("${hotel.knowledge-dir}") String knowledgeDir) {
        this.knowledgeDir = Path.of(knowledgeDir);
    }

    @GetMapping("/api/knowledge")
    public KnowledgeResponse knowledge() {
        if (!Files.isDirectory(knowledgeDir)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Knowledge directory not found: " + knowledgeDir.toAbsolutePath());
        }
        try (Stream<Path> files = Files.list(knowledgeDir)) {
            List<Path> markdown = files
                    .filter(p -> p.getFileName().toString().endsWith(".md"))
                    .sorted()
                    .toList();
            StringBuilder text = new StringBuilder();
            for (Path file : markdown) {
                text.append(forAgent(Files.readString(file, StandardCharsets.UTF_8))).append("\n\n");
            }
            return new KnowledgeResponse(markdown.size(), text.toString().strip());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read knowledge base", e);
        }
    }

    /**
     * Removes quoted notes ("> ...") from the text the agent sees.
     * They are notes for people reading the repository (e.g. "fictional data"),
     * not facts the assistant should tell guests.
     */
    static String forAgent(String markdown) {
        return markdown.lines()
                .filter(line -> !line.stripLeading().startsWith(">"))
                .collect(java.util.stream.Collectors.joining("\n"))
                .strip();
    }

    public record KnowledgeResponse(int files, String text) {
    }
}
