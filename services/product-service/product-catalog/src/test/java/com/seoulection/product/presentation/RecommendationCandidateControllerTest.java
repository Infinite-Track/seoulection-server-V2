package com.seoulection.product.presentation;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecommendationCandidateControllerTest {
    @Test void rejectsMissingOrIncorrectServiceKeyBeforeDatabaseAccess() {
        var jdbc=mock(JdbcTemplate.class);
        var controller=new RecommendationCandidateController(jdbc);
        ReflectionTestUtils.setField(controller,"serviceKey","expected-key");
        assertThrows(ResponseStatusException.class,()->controller.candidates(500,""));
        assertThrows(ResponseStatusException.class,()->controller.candidates(500,"wrong-key"));
        verifyNoInteractions(jdbc);
    }
}
