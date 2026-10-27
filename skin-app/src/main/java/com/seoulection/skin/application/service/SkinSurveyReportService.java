package com.seoulection.skin.application.service;

import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.exception.SurveyNotSubmittedException;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * 회원이 사진 없이 "설문만"으로 받는 리포트를 만든다(V1 SkinSurveyReportService 와 같다).
 *
 * <p>리포트에는 사진 지표만 저장한다는 규칙({@link SkinScoreCombiner})을 그대로 따른다 — 사진 지표가 빈 리포트를
 * 남기고, 점수는 사진 리포트처럼 조회·추천 때 저장된 최신 설문과 합쳐 채운다. 설문 답은 호출 전에
 * {@code POST /api/v1/survey}로 저장돼 있어야 한다. 이 리포트로 {@code POST /api/v1/products/recommend}를
 * 부르면 추천 앱이 {@code recommendation-input}으로 점수를 받아 기록(recommendation_item)에 리포트 단위로 남긴다.
 *
 * <p>나중에 사진을 찍으면 새 리포트가 생긴다(이 행에 사진을 채우지 않는다 — 분석 한 번 = 리포트 하나).
 * 동의 확인은 사진 분석처럼 컨트롤러가 먼저 한다.
 */
@Service
@RequiredArgsConstructor
public class SkinSurveyReportService {

    private final SkinReportRepository skinReportRepository;
    private final SurveyFeatureResolver surveyFeatureResolver;
    private final SkinScoreCombiner skinScoreCombiner;

    public SkinAnalysisReportResult create(Long userId) {
        var surveyInput = surveyFeatureResolver.resolve(userId);
        if (surveyInput.categoryScores().isEmpty()) {
            throw new SurveyNotSubmittedException(userId);
        }
        SkinReport saved = skinReportRepository.save(
                SkinReport.surveyOnly(userId, surveyInput.skinTypeCode(), Instant.now()));
        return SkinAnalysisReportResult.from(saved, skinScoreCombiner.combine(saved.categories(), surveyInput));
    }
}
