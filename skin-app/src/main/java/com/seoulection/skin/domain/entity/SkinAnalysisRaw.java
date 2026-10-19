package com.seoulection.skin.domain.entity;

import java.time.Instant;
import java.util.List;

/**
 * 분석기의 <b>원본 응답을 무손실로</b> 담는 순수 도메인 엔티티. 공급자가 달라도 같은 컬렉션에 같은 모양으로 둔다.
 *
 * <p>왜 원본을 따로 두나: 가공 리포트({@link SkinReport})는 표준 지표로 줄이며 정보를 버린다. 매핑 규칙이 바뀌거나
 * 새 지표가 필요할 때, 원본만 있으면 이미지 재촬영·API 재호출 없이 다시 가공할 수 있다. 또 AILabTools 와 자체 모델의
 * 결과를 같은 사진에 대해 나란히 비교하는 자료도 이 원본이다({@code requestId} 로 묶는다).
 *
 * <p>Mongo {@code @Document} 매핑은 {@code adapter.out.persistence.mongo.SkinAnalysisRawDocument}가
 * 담당한다. {@code rawResponse}의 타입은 "스키마리스 JSON 통째"라는 도메인 개념 자체라 {@code org.bson.Document}를 그대로 쓴다.
 *
 * @param id           영속 시 Mongo가 부여하는 ObjectId 문자열. 신규는 {@code null}.
 * @param provider     원본 출처("ailabtools" / "model"). 재가공 시 어느 매퍼를 쓸지 식별.
 * @param modelVersion 자체 모델 버전. AILabTools 는 {@code null}.
 * @param requestId    비동기 분석 요청 id. 같은 요청의 AILabTools 원문(그림자 호출)과 모델 원문이 이 값으로 묶인다.
 *                     동기 {@code /analyze} 경로의 원문은 {@code null}.
 * @param analyzedAt   분석 시각(시간순 조회·재처리 배치 기준).
 * @param rawResponse  분석기가 준 JSON 통째(무손실).
 * @param poses        분석에 들어간 사진 방향 — {@code ["front"]} 또는 {@code ["front","left","right"]}.
 *                     이 필드를 기록하기 전에 저장된 원본은 {@code null}이다(당시엔 전부 정면 1장이었다).
 */
public record SkinAnalysisRaw(
        String id,
        String provider,
        String modelVersion,
        String requestId,
        Instant analyzedAt,
        org.bson.Document rawResponse,
        List<String> poses
) {
}
