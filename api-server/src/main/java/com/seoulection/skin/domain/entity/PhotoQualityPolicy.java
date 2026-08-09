package com.seoulection.skin.domain.entity;

/**
 * 사진 선명도(품질) 정보가 없을 때 쓰는 <b>기본 사진 가중치</b>. 관리자가 어드민에서 조정한다.
 *
 * <p>{@code SkinReport.photoSharpness}가 있으면 그 값을 그대로 photoWeight로 쓴다 — 이 정책은
 * 그게 <b>없을 때만</b>(선명도 정보가 없는 사진, 옛 리포트, Mock 분석기 등) 개입한다.
 * 서비스 전체에 딱 1행인 설정값이다({@code SurveyOption.value}와 같은 이유로 코드가 아니라 데이터다).
 *
 * @param defaultPhotoWeight 선명도 정보가 없을 때 쓰는 사진 비중(0.0~1.0). 1.0이면 사진을 전적으로
 *                            신뢰하는 것과 같고, 낮출수록 설문 비중이 커진다.
 */
public record PhotoQualityPolicy(double defaultPhotoWeight) {

    /** 어드민이 아직 값을 안 넣었거나 시더가 실행 전일 때의 안전한 기본값 — 사진 30% : 설문 70%. */
    public static PhotoQualityPolicy defaults() {
        return new PhotoQualityPolicy(0.3);
    }
}
