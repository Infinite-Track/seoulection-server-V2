package com.seoulection.product.admin.application.service;

import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class FunctionalReviewService {
    private static final Set<String> CATEGORIES = Set.of("WHITENING", "WRINKLE_IMPROVEMENT",
            "UV_PROTECTION", "ACNE_RELIEF", "SKIN_BARRIER_RECOVERY", "STRETCH_MARKS");
    private final MongoTemplate mongo;

    public void review(String id, List<String> categories, List<String> evidenceUrls, String note) {
        if (categories == null || categories.stream().anyMatch(c -> c == null || !CATEGORIES.contains(c.trim().toUpperCase(Locale.ROOT)))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid functional category");
        }
        var normalized = categories.stream().map(c -> c.trim().toUpperCase(Locale.ROOT)).distinct().toList();
        var product = mongo.findById(id, Document.class, "products");
        if (product == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String status = product.getString("status");
        Object ingredients = product.get("ingredients");
        String next = nextStatus(status, ingredients instanceof List<?> list && !list.isEmpty());
        // Partial update preserves pipeline fields not modelled by this service.
        var update = new Update().set("function", normalized).set("status", next)
                .set("updated_at", Instant.now());
        if (evidenceUrls != null) update.set("functional_review.evidence_urls", evidenceUrls);
        if (note != null) update.set("functional_review.note", note);
        var query = Query.query(Criteria.where("_id").is(product.get("_id")).and("status").is(status));
        if (mongo.updateFirst(query, update, "products").getMatchedCount() == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Product changed; reload and retry");
        }
    }

    static String nextStatus(String current, boolean hasIngredients) {
        if (current == null || Set.of("NOT_FOUND", "COMPLETE", "SUMMARIZED").contains(current) || !hasIngredients) {
            return current;
        }
        return "READY_FOR_INCIAPI";
    }
}
