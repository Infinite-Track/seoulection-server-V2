package com.seoulection.legal.presentation;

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

    // 법률 본문은 Java 문자열로 복제하지 않는다. 법무 검토가 끝난 한국어 Markdown 원문만
    // resources/legal 아래에서 교체하면 API와 화면이 항상 같은 문서를 보게 된다.
    private static final Map<String, String> DOCUMENT_PATHS = Map.of(
            "terms", "legal/terms.ko.md",
            "privacy", "legal/privacy.ko.md",
            "ai-analysis", "legal/ai-analysis.ko.md"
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
                .orElse("Seoulection 법률 문서");
    }

    private String markdownEffectiveDate(String content) {
        return content.lines()
                .filter(line -> line.startsWith("> 시행일:"))
                .map(line -> line.substring("> 시행일:".length()).trim())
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
