package com.seoulection.skin.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.application.service.SkinScoreCombiner;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecommendationInputControllerTest {
    @Test void anotherUsersReportNeverProducesRecommendationInput() {
        var reports=mock(SkinReportRepository.class);
        var surveys=mock(SurveyFeatureResolver.class);
        var combiner=mock(SkinScoreCombiner.class);
        when(reports.findById(11L)).thenReturn(Optional.of(new SkinReport(11L,99L,null,"mock",null,"dry",List.of(),Instant.now(),null)));
        var controller=new RecommendationInputController(reports,surveys,combiner);
        var error=assertThrows(ResponseStatusException.class,()->controller.input(11L,new AuthenticatedUser(7L,"token",Instant.now().plusSeconds(60))));
        assertEquals(404,error.getStatusCode().value());
        verifyNoInteractions(surveys,combiner);
    }

    @Test void guestInputWithoutSkinTypeDoesNotCrash() {
        // SKIN_TYPE_CHECK 미응답·NOT_SURE·계산 불가 조합이면 피부 타입이 null 이다 — Map.of 였을 때 NPE 로 503 이 났다.
        var reports=mock(SkinReportRepository.class);
        var surveys=mock(SurveyFeatureResolver.class);
        var combiner=mock(SkinScoreCombiner.class);
        when(surveys.resolveFromSubmission(List.of(),List.of())).thenReturn(SurveyDerivedInput.of(List.of(),List.of()));
        var controller=new RecommendationInputController(reports,surveys,combiner);
        var body=controller.guest(new RecommendationInputController.GuestInput(List.of(),List.of()));
        assertNull(body.get("skin_type_code"));
        assertNull(body.get("skin_type_source"));
        assertTrue(body.containsKey("categories"));
    }
}
