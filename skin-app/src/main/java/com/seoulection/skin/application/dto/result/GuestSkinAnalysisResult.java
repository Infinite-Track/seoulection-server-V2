package com.seoulection.skin.application.dto.result;

import java.time.Instant;
import java.util.List;

/**
 * 비회원 사진 분석 응답 — 회원 리포트 응답({@link SkinAnalysisReportResult})과 같은 필드에 저장용 티켓만 더했다(V1 과 같은 모양).
 * 저장된 리포트가 아니라서 {@code skinReportId} 는 항상 {@code null} 이다.
 *
 * @param categories          사진 지표(신뢰 지표만, 등급 판정 포함). 설문 전이라 CORE(수분 등)는 없다.
 * @param trustedCategoryKeys 사진으로 잰 지표 — 설문에서 이 지표의 문항은 묻지 않는다
 * @param claimToken          로그인 뒤 {@code POST /api/v1/skin/guest-analyze/claim} 에 보내면 회원 리포트로 저장된다(2시간, 1회)
 * @param analysisId          이 분석의 id. 비회원 피드백에 실어 보내면 저장할 때 그 회원에게 이어진다
 */
public record GuestSkinAnalysisResult(
        Long skinReportId,
        String skinType,
        String skinTypeCode,
        List<SkinCategoryResult> categories,
        List<String> topConcerns,
        Instant analyzedAt,
        List<String> trustedCategoryKeys,
        String claimToken,
        String analysisId
) {
}
