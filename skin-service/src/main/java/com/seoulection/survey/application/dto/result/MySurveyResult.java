package com.seoulection.survey.application.dto.result;

/**
 * "내 설문" 조회 결과 — 제출한 응답 하나, 없으면 {@code response == null}.
 *
 * <p><b>왜 응답을 그대로 반환하지 않고 감싸나:</b> 아직 제출하지 않은 사용자에게 404를 주면 프론트가
 * "정상 상태"를 에러 핸들링으로 처리해야 한다. 미제출은 <b>오류가 아니라 정상</b>이므로 200에
 * {@code {"response": null}}을 준다({@code SkinProfileResult} 패턴). 프론트는 {@code response == null}만 보고
 * "아직 미제출" 화면을 그린다.
 *
 * <p>{@code submitted} 같은 플래그는 두지 않는다 — {@code response}의 존재 여부와 같은 사실을 두 곳에 적는 것이라
 * 둘이 어긋나는 상태를 표현할 수 있게 된다.
 */
public record MySurveyResult(SurveyResult response) {

    /** 아직 한 번도 제출하지 않은 사용자. */
    public static MySurveyResult empty() {
        return new MySurveyResult(null);
    }
}
