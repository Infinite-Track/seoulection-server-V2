package com.seoulection.skin.domain.entity;

import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.skin.domain.vo.ModelAnalysisResult;

import java.time.Instant;
import java.util.List;

/**
 * 가공된 11지표 피부 리포트 — <b>순수 도메인 엔티티</b>(영속 기술 무의존).
 *
 * <p>원본 무손실 보관은 {@link SkinAnalysisRaw}가 맡고, 이쪽은 사용자에게 보여준 "결과"를
 * 사용자별로 남겨 이력 조회·추천 도메인의 입력으로 쓴다. 두 저장소는 JOIN하지 않고
 * {@code rawId}(Mongo {@code _id})로 앱이 다리를 놓는다.
 *
 * <p>JPA/jsonb 매핑 같은 영속 관심사는 이 클래스가 모른다 —
 * {@code infrastructure.persistence.jpa.SkinReportJpaEntity}가 도메인↔영속 변환을 담당한다.
 * 항목 타입 {@link CategoryScore}는 응답 dto와 공유하는 값 객체다(중복 제거).
 *
 * @param id           저장 전에는 {@code null}(영속 시 부여). 신규 생성은 {@link #of}를 쓴다.
 * @param userId       로그인 사용자(users.id). 로그인 필수라 not null.
 * @param rawId        Mongo 원본 _id. 원본 없는 Mock 경로는 {@code null}.
 * @param skinType     한글 표기(예: "중성")
 * @param skinTypeCode 머신 코드(예: "normal") — 추천 도메인 매칭용 안정 키
 * @param categories     11지표 스냅샷(무손실)
 * @param topConcerns    점수 낮은 순 Top3 카테고리 key
 * @param analyzedAt     분석 시각
 * @param photoSharpness 프론트가 촬영 시점에 계산해 <b>선택으로</b> 함께 보낸 사진 선명도(0.0~1.0).
 *                       안 보내면 {@code null}. 서버는 품질 원자료로만 보관하며, 이 값을 사진 비중으로
 *                       직접 사용하지 않는다.
 * @param modelResult    자체 모델 워커의 결과(비동기 경로, {@code skin.analysis.completed.v1}). 아직 안 왔거나
 *                       동기 경로로만 분석했으면 {@code null}.
 */
public record SkinReport(
        Long id,
        Long userId,
        String rawId,
        String skinType,
        String skinTypeCode,
        List<CategoryScore> categories,
        List<String> topConcerns,
        Instant analyzedAt,
        Double photoSharpness,
        ModelAnalysisResult modelResult
) {

    /** 아직 저장되지 않은 신규 리포트(id 미부여). */
    public static SkinReport of(Long userId, String rawId,
                                String skinType, String skinTypeCode,
                                List<CategoryScore> categories, List<String> topConcerns,
                                Instant analyzedAt, Double photoSharpness) {
        return new SkinReport(null, userId, rawId, skinType, skinTypeCode,
                categories, topConcerns, analyzedAt, photoSharpness, null);
    }
}
