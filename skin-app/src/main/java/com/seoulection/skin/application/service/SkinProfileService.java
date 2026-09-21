package com.seoulection.skin.application.service;

import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.dto.result.SkinProfileResult;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * "내 피부 프로필" 조회 유스케이스 — 저장된 리포트를 <b>읽기만</b> 한다(분석하지 않는다).
 *
 * <p>분석({@link SkinAnalysisService})과 분리한 이유: 분석은 외부 분석기를 호출하고 두 저장소에 쓰는
 * 무거운 쓰기 유스케이스이고, 이쪽은 조회 한 번이다. 한 서비스에 묶으면 조회가 분석기 의존성을
 * 끌고 다니게 된다.
 */
@Service
@RequiredArgsConstructor
public class SkinProfileService {

    private final SkinReportRepository skinReportRepository;
    private final SurveyFeatureResolver surveyFeatureResolver;
    private final SkinScoreCombiner skinScoreCombiner;

    /**
     * 이 사용자의 가장 최근 리포트. <b>다른 사용자의 것을 볼 수 없다</b> — 조회 자체가 userId로 시작하므로
     * 소유권 검사가 따로 필요 없다(id를 받아 나중에 대조하는 방식이 아니다).
     *
     * <p>아직 분석하지 않았으면 빈 프로필. 오류가 아니다.
     */
    public SkinProfileResult findMyProfile(Long userId) {
        var surveyInput = surveyFeatureResolver.resolve(userId);
        return skinReportRepository.findLatestByUserId(userId)
                .map(report -> SkinAnalysisReportResult.from(report,
                        skinScoreCombiner.combine(report.categories(), surveyInput)))
                .map(SkinProfileResult::new)
                .orElseGet(SkinProfileResult::empty);
    }
}
