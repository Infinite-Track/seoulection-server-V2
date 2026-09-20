package com.seoulection.skin.presentation;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.application.SkinScoreCombiner;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.survey.application.SurveyFeatureResolver;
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
        when(reports.findById(11L)).thenReturn(Optional.of(new SkinReport(11L,99L,null,"Dry","dry",List.of(),List.of(),Instant.now(),null)));
        var controller=new RecommendationInputController(reports,surveys,combiner);
        var error=assertThrows(ResponseStatusException.class,()->controller.input(11L,new AuthenticatedUser(7L,"token",Instant.now().plusSeconds(60))));
        assertEquals(404,error.getStatusCode().value());
        verifyNoInteractions(surveys,combiner);
    }
}
