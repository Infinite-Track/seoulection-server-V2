package com.seoulection.skin.application.dto.result;

import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.skin.domain.vo.TopConcerns;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * 피부 리포트 응답 — 분석 직후와 저장된 프로필 조회가 <b>같은 형태</b>다(프론트가 같은 파서로 다룬다).
 *
 * <p>{@code categories}는 사진 값과 설문 값을 합친 <b>최종</b> 지표이고, {@code topConcerns}는 그 최종 지표에서 뽑는다.
 * 어느 분석기가 만들었는지는 응답에 싣지 않는다 — 클라이언트 계약이 공급자에 묶이지 않게. 대신 <b>어느 지표가 사진에서 왔는지</b>
 * ({@code trustedCategoryKeys})를 싣는다 — 프론트는 이 지표의 설문 문항({@code featureKey} 가 여기 있는 {@code PHOTO_SUBSTITUTE})을 묻지 않는다.
 *
 * @param skinType     피부 타입 표기(영문). {@code skinTypeCode}가 없거나 모르는 코드면 {@code null}.
 * @param skinTypeCode 피부 타입 머신 코드. 모델 경로에서 설문이 "모름"이거나 없으면 {@code null}.
 * @param trustedCategoryKeys 사진으로 잰 지표 키({@link PhotoAnalysisProvider}). 나머지 지표는 설문에서 왔다.
 * @param source       "PHOTO"(사진 분석) 또는 "SURVEY"(사진 없이 설문만). 화면이 설문 기준 리포트임을 표시할 때 쓴다.
 */
public record SkinAnalysisReportResult(
        Long skinReportId,
        String skinType,
        String skinTypeCode,
        List<SkinCategoryResult> categories,
        List<String> topConcerns,
        Instant analyzedAt,
        List<String> trustedCategoryKeys,
        String source
) {

    /** 저장된 리포트 + 설문과 합친 최종 지표. */
    public static SkinAnalysisReportResult from(SkinReport report, List<CategoryScore> combined) {
        return new SkinAnalysisReportResult(
                report.id(),
                displayNameOf(report.skinTypeCode()),
                report.skinTypeCode(),
                combined.stream().map(SkinCategoryResult::from).toList(),
                TopConcerns.of(combined),
                report.analyzedAt(),
                PhotoAnalysisProvider.trustedAmong(report.provider(),
                        report.categories().stream().map(CategoryScore::key).toList()),
                report.source().name());
    }

    private static String displayNameOf(String code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(SkinType.values())
                .filter(t -> t.code().equals(code))
                .map(SkinType::displayName)
                .findFirst()
                .orElse(null);
    }
}
