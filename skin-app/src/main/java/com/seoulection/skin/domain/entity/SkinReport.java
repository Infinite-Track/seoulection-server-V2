package com.seoulection.skin.domain.entity;

import com.seoulection.skin.domain.enums.SkinReportSource;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.time.Instant;
import java.util.List;

/**
 * 가공된 피부 리포트 — <b>순수 도메인 엔티티</b>(영속 기술 무의존).
 *
 * <p>"그 시점에 사진으로 잰 표준 지표"의 기록이다. 어느 분석기가 만들었든 모양이 같다 — 공급자 고유 값
 * (AILabTools 의 부위별 좌표, 자체 모델의 등급·기대값 등)은 여기 없고 Mongo 원문({@link SkinAnalysisRaw})에만 있다.
 * 두 저장소는 JOIN 하지 않고 {@code rawId} 로 앱이 다리를 놓는다.
 *
 * <p>설문 값은 저장하지 않는다 — 설문은 사진과 따로 바뀌고(다시 답하면 바로 반영돼야 한다), 문항·지표 매핑과
 * good/okay/bad 경계는 어드민 데이터라 조회 때 {@code SkinScoreCombiner} 가 합친다.
 *
 * @param id             저장 전에는 {@code null}(영속 시 부여). 신규 생성은 {@link #of}를 쓴다.
 * @param userId         로그인 사용자(users.id). 로그인 필수라 not null.
 * @param rawId          Mongo 원본 _id. 원본 없는 Mock 경로는 {@code null}.
 * @param provider       리포트를 만든 분석기("ailabtools" / "model" / "mock"). 비교·전환 추적용 꼬리표.
 * @param modelVersion   자체 모델의 버전(예: "skin v2 2026-10-04"). 외부 API·Mock 은 {@code null}.
 * @param skinTypeCode   피부 타입 머신 코드(예: "normal"). 모델 경로는 설문에서 채우며, 모름·무응답이면 {@code null}.
 * @param categories     사진으로 잰 지표. AILabTools 는 10개, 자체 모델은 모공·주름·색소 3개 — 10개가 아니어도 된다.
 * @param analyzedAt     분석 시각
 * @param photoSharpness 프론트가 촬영 시점에 계산해 <b>선택으로</b> 함께 보낸 사진 선명도(0.0~1.0). 안 보내면 {@code null}.
 * @param source         사진 분석인지 설문만인지. 설문만이면 {@code provider}가 없고 {@code categories}가 비어 있다
 *                       ({@link #surveyOnly}).
 */
public record SkinReport(
        Long id,
        Long userId,
        String rawId,
        String provider,
        String modelVersion,
        String skinTypeCode,
        List<CategoryScore> categories,
        Instant analyzedAt,
        Double photoSharpness,
        SkinReportSource source
) {

    /** 사진 분석 리포트 — {@code source}를 받기 전부터 쓰던 생성자. */
    public SkinReport(Long id, Long userId, String rawId, String provider, String modelVersion,
                      String skinTypeCode, List<CategoryScore> categories, Instant analyzedAt,
                      Double photoSharpness) {
        this(id, userId, rawId, provider, modelVersion, skinTypeCode, categories, analyzedAt, photoSharpness,
                SkinReportSource.PHOTO);
    }

    /** 아직 저장되지 않은 신규 리포트(id 미부여). */
    public static SkinReport of(Long userId, String rawId, String provider, String modelVersion,
                                String skinTypeCode, List<CategoryScore> categories,
                                Instant analyzedAt, Double photoSharpness) {
        return new SkinReport(null, userId, rawId, provider, modelVersion, skinTypeCode,
                categories, analyzedAt, photoSharpness, SkinReportSource.PHOTO);
    }

    /**
     * 회원이 사진 없이 설문만으로 받은 리포트(id 미부여). 사진 지표·분석기가 없으니 {@code categories}는 비어 있고,
     * 점수는 조회 때 최신 설문과 합쳐 채운다. 피부 타입은 자체 모델 리포트처럼 설문에서 채운다(모름·무응답이면 {@code null}).
     */
    public static SkinReport surveyOnly(Long userId, String skinTypeCode, Instant analyzedAt) {
        return new SkinReport(null, userId, null, null, null, skinTypeCode, List.of(), analyzedAt, null,
                SkinReportSource.SURVEY);
    }
}
