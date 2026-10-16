package com.seoulection.skin.domain.vo;

import java.time.Instant;
import java.util.Map;

/**
 * 자체 모델 워커(skin-model-worker)가 돌려준 분석 결과 — {@code skin.analysis.completed.v1} 의 본문을 리포트에 붙여 둔 것.
 *
 * <p>AILabTools 의 11지표({@link CategoryScore})와 구조가 다르다(얼굴 <b>부위별</b> 점수·지표, 피부 나이).
 * 섞어서 가공하지 않고 원형대로 보관하며, 두 결과를 어떻게 합칠지는 추후 정책으로 정한다.
 *
 * @param totalScore   전체 점수(0~100)
 * @param regionScores 부위별 점수 — forehead·glabella·eyes·cheeks → 0~100
 * @param metrics      부위별 세부 지표(주름 등급·모공 수 등). 계약 스키마의 {@code metrics} 를 그대로 둔다
 * @param skinAge      모델이 추정한 피부 나이
 * @param modelVersion 결과를 만든 모델 버전
 * @param completedAt  모델이 분석을 끝낸 시각(이벤트의 {@code occurredAt})
 */
public record ModelAnalysisResult(
        Double totalScore,
        Map<String, Double> regionScores,
        Map<String, Object> metrics,
        Double skinAge,
        String modelVersion,
        Instant completedAt
) {
}
