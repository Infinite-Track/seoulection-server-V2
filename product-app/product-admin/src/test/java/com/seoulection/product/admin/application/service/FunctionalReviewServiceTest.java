package com.seoulection.product.admin.application.service;

import com.mongodb.client.result.UpdateResult;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FunctionalReviewServiceTest {
    @Test void writesV1FieldsWithoutReplacingPipelineDocument() {
        var mongo = mock(MongoTemplate.class);
        when(mongo.findById("p", Document.class, "products")).thenReturn(
                new Document("_id", "p").append("status", "INGREDIENTS_ADDED").append("ingredients", List.of("Water"))
                        .append("inciapi_raw_data", "must survive"));
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq("products")))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));
        new FunctionalReviewService(mongo).review("p", List.of("whitening", "WHITENING"), null, null);
        var update = org.mockito.ArgumentCaptor.forClass(Update.class);
        verify(mongo).updateFirst(any(Query.class), update.capture(), eq("products"));
        var fields = (Document) update.getValue().getUpdateObject().get("$set");
        assertEquals(List.of("WHITENING"), fields.get("function"));
        assertEquals("READY_FOR_INCIAPI", fields.get("status"));
        assertFalse(fields.containsKey("inciapi_raw_data"));
        verify(mongo, never()).save(any(), anyString());
    }

    @Test void preservesCompletedAndMissingIngredientStatesLikeV1() {
        for (String status : List.of("NOT_FOUND", "COMPLETE", "SUMMARIZED")) {
            assertEquals(status, FunctionalReviewService.nextStatus(status, true));
        }
        assertEquals("PENDING", FunctionalReviewService.nextStatus("PENDING", false));
    }

    @Test void invalidCategoryDoesNotWrite() {
        var mongo = mock(MongoTemplate.class);
        assertThrows(ResponseStatusException.class,
                () -> new FunctionalReviewService(mongo).review("p", List.of("UNKNOWN"), null, null));
        verifyNoInteractions(mongo);
    }
}
