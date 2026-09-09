package com.seoulection.product.admin.presentation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;

/** Docker 내부 관리자만 호출하는 판매 링크 관리 API다. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/admin/v1/products/{productId}/purchase-links")
public class AdminProductPurchaseLinkController {
    private final JdbcTemplate jdbc;

    @Value("${app.service-api-key:}")
    private String serviceKey;

    @GetMapping
    public List<LinkResponse> list(@PathVariable String productId,
                                   @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        requireServiceKey(key);
        return jdbc.query("""
                select id, url, domain, region, active, verified_at
                from products_url where product_id = ? order by created_at desc, id desc
                """, (rs, row) -> new LinkResponse(rs.getLong("id"), rs.getString("url"),
                rs.getString("domain"), rs.getString("region"), rs.getBoolean("active"),
                rs.getObject("verified_at", Instant.class)), productId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LinkResponse add(@PathVariable String productId, @Valid @RequestBody LinkRequest request,
                            @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        requireServiceKey(key);
        if (jdbc.queryForObject("select count(*) from products_catalog where id = ?", Long.class, productId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다.");
        }
        URI uri;
        try { uri = URI.create(request.url().trim()); } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 URL을 입력해 주세요.");
        }
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "http 또는 https URL을 입력해 주세요.");
        }
        String region = request.region() == null || request.region().isBlank() ? "US" : request.region().trim().toUpperCase();
        Long id = jdbc.queryForObject("""
                insert into products_url(product_id, url, domain, region, active, verified_at, created_at, updated_at)
                values (?, ?, ?, ?, true, current_timestamp, current_timestamp, current_timestamp) returning id
                """, Long.class, productId, uri.toString(), uri.getHost().toLowerCase(), region);
        return new LinkResponse(id, uri.toString(), uri.getHost().toLowerCase(), region, true, Instant.now());
    }

    @PatchMapping("/{linkId}/active")
    public void changeActive(@PathVariable String productId, @PathVariable Long linkId,
                             @RequestParam boolean active,
                             @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        requireServiceKey(key);
        if (jdbc.update("update products_url set active = ?, updated_at = current_timestamp where id = ? and product_id = ?", active, linkId, productId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private void requireServiceKey(String actual) {
        if (serviceKey.isBlank() || !MessageDigest.isEqual(serviceKey.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    public record LinkRequest(@NotBlank String url, String region) { }
    public record LinkResponse(Long id, String url, String domain, String region, boolean active, Instant verifiedAt) { }
}
