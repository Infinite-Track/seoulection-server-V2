package com.seoulection.recommendation.application;

import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

@Component
public class RecommendationHistoryCursorCodec {

    public String encode(RecommendationHistoryCursor cursor) {
        String raw = cursor.recommendedAt() + "|" + cursor.batchId();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public RecommendationHistoryCursor decode(String encodedCursor) {
        if (encodedCursor == null || encodedCursor.isBlank()) {
            return null;
        }

        try {
            String raw = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            int delimiter = raw.lastIndexOf('|');
            if (delimiter <= 0 || delimiter == raw.length() - 1) {
                throw new IllegalArgumentException("커서 구분자 누락");
            }

            Instant recommendedAt = Instant.parse(raw.substring(0, delimiter));
            UUID batchId = UUID.fromString(raw.substring(delimiter + 1));
            return new RecommendationHistoryCursor(recommendedAt, batchId);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new RecommendationHistoryException(
                    RecommendationHistoryException.Reason.INVALID_CURSOR,
                    "추천 이력 커서 해석 실패 cursor=" + encodedCursor,
                    e
            );
        }
    }
}
