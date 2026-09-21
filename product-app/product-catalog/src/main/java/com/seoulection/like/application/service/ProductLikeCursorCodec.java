package com.seoulection.like.application.service;

import com.seoulection.like.domain.exception.ProductLikeException;
import com.seoulection.like.domain.vo.ProductLikeCursor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;

@Component
public class ProductLikeCursorCodec {

    public String encode(ProductLikeCursor cursor) {
        String raw = cursor.likedAt() + "|" + cursor.productId();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public ProductLikeCursor decode(String encodedCursor) {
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
                throw new IllegalArgumentException("커서 구분자 또는 productId 누락");
            }

            return new ProductLikeCursor(
                    Instant.parse(raw.substring(0, delimiter)),
                    raw.substring(delimiter + 1)
            );
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new ProductLikeException(
                    ProductLikeException.Reason.INVALID_CURSOR,
                    "좋아요 이력 커서 해석 실패 cursor=" + encodedCursor,
                    e
            );
        }
    }
}
