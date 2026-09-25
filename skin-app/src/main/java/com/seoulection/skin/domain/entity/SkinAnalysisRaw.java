package com.seoulection.skin.domain.entity;

import java.time.Instant;
import java.util.List;

/**
 * 외부 분석기(AILabTools)의 <b>원본 응답을 무손실로</b> 담는 순수 도메인 엔티티.
 *
 * <p>왜 원본을 따로 두나: 우리는 이 긴 JSON을 8카테고리로 줄이며 정보를 버린다.
 * 매핑 규칙이 바뀌거나 새 지표가 필요할 때, 원본만 있으면 이미지 재촬영·API 재호출 없이
 * 저장된 원본을 다시 가공할 수 있다. 가공 결과(8카테고리)는 {@link SkinReport}로 가고, 이쪽은 원본 전용.
 *
 * <p>Mongo {@code @Document} 매핑은 {@code infrastructure.persistence.mongo.SkinAnalysisRawDocument}가
 * 담당한다. 다만 {@code rawResponse}의 타입은 "스키마리스 JSON 통째"라는 도메인 개념 자체라
 * {@code org.bson.Document}를 그대로 쓴다(더 순수한 표현이 없음 — 무손실이 목적).
 *
 * @param id           영속 시 Mongo가 부여하는 ObjectId 문자열. 신규는 {@code null}.
 * @param provider     원본 출처(예: "ailabtools"). 재가공 시 어느 매퍼를 쓸지 식별.
 * @param analyzedAt   분석 시각(시간순 조회·재처리 배치 기준).
 * @param rawResponse  API가 준 JSON 통째(무손실).
 * @param poses        분석에 들어간 사진 방향 — {@code ["front"]} 또는 {@code ["front","left","right"]}.
 *                     같은 provider라도 1장·3장 분석은 원본의 의미가 다르다(측면 결과 유무). 재가공·모델 비교 때 구분용.
 *                     이 필드를 기록하기 전에 저장된 원본은 {@code null}이다(당시엔 전부 정면 1장이었다).
 */
public record SkinAnalysisRaw(
        String id,
        String provider,
        Instant analyzedAt,
        org.bson.Document rawResponse,
        List<String> poses
) {
}
