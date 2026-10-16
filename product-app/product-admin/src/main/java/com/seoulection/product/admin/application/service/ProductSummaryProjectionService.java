package com.seoulection.product.admin.application.service;

import com.seoulection.contract.pipeline.ProductSummarizedV1;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;

import static org.springframework.data.mongodb.core.query.Criteria.where;

@Service
@RequiredArgsConstructor
public class ProductSummaryProjectionService {

    private static final List<String> SCORE_FIELDS = List.of(
            "dark_circle", "wrinkle", "oily_intensity", "pores", "blackhead", "acne",
            "sensitivity", "melanin", "water", "rough", "red_spot", "skin_type_dry",
            "skin_type_combination", "skin_type_normal", "skin_type_oily", "allergen_risk",
            "pregnancy_risk", "comedogenicity_risk", "fragrance_risk", "irritancy_risk");

    private final MongoTemplate mongo;
    private final JdbcTemplate jdbc;

    @Transactional
    public void project(ProductSummarizedV1 event) {
        Document summarized = mongo.findById(event.mongoId(), Document.class, "products_summarized");
        if (summarized == null || !event.asin().equals(summarized.getString("asin"))) {
            throw new IllegalStateException("Summarized Mongo document does not match event asin=" + event.asin());
        }

        Document normalized = mongo.findOne(
                Query.query(where("asin").is(event.asin())), Document.class, "products_normalized");
        if (normalized == null) {
            throw new IllegalStateException("Normalized Mongo document is missing for asin=" + event.asin());
        }

        String productId = jdbc.query(
                        "select id from products_catalog where asin = ? order by created_at nulls last, id limit 1",
                        (rs, row) -> rs.getString(1), event.asin())
                .stream().findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Product catalog row is missing for asin=" + event.asin()));

        Object[] scores = SCORE_FIELDS.stream()
                .map(field -> requiredNumber(normalized, field))
                .toArray();
        Object[] args = new Object[23];
        args[0] = productId;
        System.arraycopy(scores, 0, args, 1, scores.length);
        args[21] = Timestamp.from(event.updatedAt());
        args[22] = productId;

        jdbc.update("""
                insert into products_normalized (
                    product_id, dark_circle, wrinkle, oily_intensity, pores, blackhead, acne,
                    sensitivity, melanin, water, rough, red_spot, skin_type_dry,
                    skin_type_combination, skin_type_normal, skin_type_oily, allergen_risk,
                    pregnancy_risk, comedogenicity_risk, fragrance_risk, irritancy_risk, summarized_at
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (product_id) do update set
                    dark_circle=excluded.dark_circle, wrinkle=excluded.wrinkle,
                    oily_intensity=excluded.oily_intensity, pores=excluded.pores,
                    blackhead=excluded.blackhead, acne=excluded.acne,
                    sensitivity=excluded.sensitivity, melanin=excluded.melanin,
                    water=excluded.water, rough=excluded.rough, red_spot=excluded.red_spot,
                    skin_type_dry=excluded.skin_type_dry,
                    skin_type_combination=excluded.skin_type_combination,
                    skin_type_normal=excluded.skin_type_normal, skin_type_oily=excluded.skin_type_oily,
                    allergen_risk=excluded.allergen_risk, pregnancy_risk=excluded.pregnancy_risk,
                    comedogenicity_risk=excluded.comedogenicity_risk,
                    fragrance_risk=excluded.fragrance_risk, irritancy_risk=excluded.irritancy_risk,
                    summarized_at=excluded.summarized_at
                where products_normalized.product_id = ?
                """, args);
    }

    private Number requiredNumber(Document document, String field) {
        Object value = document.get(field);
        if (!(value instanceof Number number)) {
            throw new IllegalStateException("Normalized field is missing or non-numeric: " + field);
        }
        return number;
    }
}
