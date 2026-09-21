package com.seoulection.product.presentation;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class RecommendationCandidateController {
    private final JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Value("${app.service-api-key:}")
    private String serviceKey;

    @GetMapping("/api/v1/products/recommendation-candidates")
    public List<Map<String, Object>> candidates(@RequestParam(defaultValue="500") int limit, @RequestHeader(value="X-Service-Key", defaultValue="") String key) {
        if (serviceKey.isBlank() || !java.security.MessageDigest.isEqual(serviceKey.getBytes(java.nio.charset.StandardCharsets.UTF_8), key.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        if (limit < 1 || limit > 500) throw new IllegalArgumentException("Candidate limit must be between 1 and 500.");
        return jdbc.queryForList("""

                SELECT
                    normalized.product_id,
                    catalog.name AS product_name,
                    catalog.brand,
                    catalog.category,
                    catalog.thumbnail_url,
                    normalized.wrinkle,
                    normalized.oily_intensity,
                    normalized.pores,
                    normalized.blackhead,
                    normalized.acne,
                    normalized.sensitivity,
                    normalized.melanin,
                    normalized.water,
                    normalized.rough,
                    normalized.red_spot,
                    normalized.skin_type_dry,
                    normalized.skin_type_combination,
                    normalized.skin_type_normal,
                    normalized.skin_type_oily,
                    normalized.allergen_risk,
                    normalized.pregnancy_risk,
                    normalized.comedogenicity_risk,
                    normalized.fragrance_risk,
                    normalized.irritancy_risk
                FROM products_normalized normalized
                JOIN products_catalog catalog
                  ON catalog.id = normalized.product_id
                LIMIT ?

            """, limit);
    }
}
