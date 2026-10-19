package com.seoulection.skin.application.dto.result;

import java.time.Instant;

/**
 * 분석기 → 서비스 사이의 내부 전달 객체(외부에 노출되는 응답 아님, 저장 대상도 아님).
 *
 * <p>한 번의 분석으로 나온 모든 산출물을 묶어 넘기는 "봉투"다. 서비스가 열어서
 * 리포트는 사용자에게 반환하고, 원본은 {@code SkinAnalysisRaw}로 만들어 저장한다.
 *
 * <ul>
 *   <li>{@code report} — 표준 지표로 가공한 결과(분석기가 주는 지표만).</li>
 *   <li>{@code provider} — 원본 출처(예: {@code "ailabtools"}, {@code "mock"}). 재가공 시 매퍼 식별용.</li>
 *   <li>{@code analyzedAt} — 분석 시각. 분석기가 <b>한 번</b> 만들어 리포트와 원본이 공유한다
 *       (원본이 리포트 구조를 들여다보지 않도록 시각을 여기로 끌어올림).</li>
 *   <li>{@code rawResponse} — 외부 API 원본 JSON(무손실, 보관용).
 *       외부 호출이 없는 Mock은 {@code null} → 서비스가 저장을 건너뛴다.</li>
 * </ul>
 */
public record SkinAnalysisResult(
        SkinCategoryReport report,
        String provider,
        Instant analyzedAt,
        org.bson.Document rawResponse
) {
}
