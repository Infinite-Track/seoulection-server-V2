package com.seoulection.skin.application.service;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 동기 피부 분석 유스케이스의 orchestration 진입점 — 분석기를 부르고 원본·리포트를 저장한 뒤 설문과 합쳐 돌려준다.
 *
 * <p>분석기는 "분석"만 담당하고, "원본 보관" 같은 부수효과(저장)는 이 서비스가 묶는다.
 * 외부 원본이 있을 때만 원본 저장소에 보관한다(원본이 없는 Mock은 건너뜀).
 *
 * <p>저장 순서는 "원본(Mongo) 먼저 → 가공(Postgres) 다음". 원본 저장이 실패하면 고아 원본 없이 끝나고,
 * 원본만 저장되고 가공이 실패하면 고아 원본만 남아 무해하다(재처리로 회수 가능).
 *
 * <p><b>알려진 한계(의도된 트레이드오프):</b> Mongo·Postgres 두 저장소는 하나의 트랜잭션으로 묶지 않는다
 * (2PC는 MVP에 과설계). 가공 리포트 저장이 실패하면 예외가 그대로 올라가 사용자는 500을 받는다 —
 * 저장 못 한 결과를 "성공"으로 위장하지 않기 위함이다("저장됨" 계약 보호). 남은 고아 원본은 무해하며
 * 추후 배치 재처리로 회수한다. 정합성 요구가 실제로 생기면 outbox/재시도로 승격할 것.
 */
@Service
@RequiredArgsConstructor
public class SkinAnalysisService {

    private final SkinAnalyzer skinAnalyzer;
    private final SkinAnalysisRawRepository rawRepository;
    private final SkinReportRepository skinReportRepository;
    private final SkinAnalysisQuota quota;
    private final SurveyFeatureResolver surveyFeatureResolver;
    private final SkinScoreCombiner skinScoreCombiner;

    /**
     * @param sharpness 프론트가 촬영 시점에 계산해 <b>선택으로</b> 함께 보낸 사진 선명도(0.0~1.0).
     *                  서버는 계산하지 않고 클라이언트 값을 품질 원자료로 저장한다.
     * @param images    정면 + (선택) 좌·우 측면. 사진이 몇 장이든 분석 1회로 센다 — 분석기 호출도 1회다.
     */
    public SkinAnalysisReportResult analyze(SkinImageSet images, Long userId, Double sharpness) {
        // ⚠️ 분석 <b>전에</b> 센다. 분석 뒤에 세면 이미 유료 API를 부른 뒤라 막는 의미가 없다.
        quota.consume(userId);

        SkinAnalysisResult result;
        try {
            result = skinAnalyzer.analyze(images);
        } catch (SkinAnalysisException e) {
            quota.refund(userId, e.reason().name());
            throw e;
        }

        // 1) 원본(있으면) → 원본 저장소 먼저. 부여된 id를 가공 행이 가리킨다(원본 없는 Mock은 rawId=null).
        //    몇 장·어느 각도로 분석했는지(poses)를 원본 옆에 남긴다 — 1장·3장 원본은 의미가 다르다.
        String rawId = null;
        if (result.rawResponse() != null) {
            SkinAnalysisRaw savedRaw = rawRepository.save(new SkinAnalysisRaw(
                    null, result.provider(), null, null, result.analyzedAt(), result.rawResponse(), images.poses()));
            rawId = savedRaw.id();
        }

        // 2) 사진으로 잰 지표 + 사용자 → 리포트 저장소. 설문 값은 저장하지 않는다(조회 때 합친다).
        SkinCategoryReport report = result.report();
        SkinReport savedReport = skinReportRepository.save(SkinReport.of(
                userId, rawId, result.provider(), null,
                report.skinTypeCode(), report.categories(), report.analyzedAt(), sharpness));

        var surveyInput = surveyFeatureResolver.resolve(userId);
        return SkinAnalysisReportResult.from(savedReport,
                skinScoreCombiner.combine(savedReport.categories(), surveyInput));
    }
}
