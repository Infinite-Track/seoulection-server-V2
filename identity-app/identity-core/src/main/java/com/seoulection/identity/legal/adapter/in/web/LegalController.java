package com.seoulection.identity.legal.adapter.in.web;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/legal")
public class LegalController {

    // Keep legal copy in Markdown resources so the API and UI always render the same document.
    private static final Map<String, String> DOCUMENT_PATHS = Map.of(
            "terms", "legal/terms-of-service.md",
            "privacy", "legal/privacy-policy.md",
            "ai-analysis", "legal/ai-cosmetic-disclaimer.md",
            "sensitive-information", "legal/sensitive-information-consent.en.md"
    );

    @GetMapping("/{document}")
    public LegalDocumentResponse getDocument(@PathVariable String document) {
        String path = DOCUMENT_PATHS.get(document);
        if (path == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "We couldn't find that document.");
        }
        return loadDocument(document, path);
    }

    private LegalDocumentResponse loadDocument(String key, String path) {
        try {
            String content = new ClassPathResource(path)
                    .getContentAsString(StandardCharsets.UTF_8);
            return new LegalDocumentResponse(
                    key,
                    markdownTitle(content),
                    markdownEffectiveDate(content),
                    content
            );
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "We couldn't load that document.",
                    exception
            );
        }
    }

    private String markdownTitle(String content) {
        return content.lines()
                .filter(line -> line.startsWith("# "))
                .map(line -> line.substring(2).trim())
                .findFirst()
                .orElse("MySeoulection Legal Document");
    }

    private String markdownEffectiveDate(String content) {
        return content.lines()
                .filter(line -> line.startsWith("> Effective date:"))
                .map(line -> line.substring("> Effective date:".length()).trim())
                .findFirst()
                .orElse("");
    }

    public record LegalDocumentResponse(
            String key,
            String title,
            String effectiveDate,
            String content
    ) {}
}
