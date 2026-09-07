package com.seoulection.skin.application.dto.result;

/**
 * "내 피부 프로필" 결과 — 가장 최근 리포트 하나, 없으면 {@code null}.
 *
 * <p><b>왜 리포트를 그대로 반환하지 않고 감싸나:</b> 아직 분석하지 않은 사용자에게 404를 주면
 * 프론트는 "정상 상태"를 에러 핸들링으로 처리해야 한다. 가입 직후 분석 전은 <b>오류가 아니라 정상</b>이므로
 * 200에 {@code {"report": null}}을 준다. 프론트는 {@code report == null}만 보고 "아직 분석 전" 화면을 그린다.
 *
 * <p>{@code analyzed} 같은 플래그는 두지 않는다 — {@code report}의 존재 여부와 같은 사실을 두 곳에
 * 적는 것이라, 둘이 어긋나는 상태를 표현할 수 있게 된다.
 */
public record SkinProfileResult(SkinAnalysisReportResult report) {

    /** 아직 한 번도 분석하지 않은 사용자. */
    public static SkinProfileResult empty() {
        return new SkinProfileResult(null);
    }
}
