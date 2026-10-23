package com.seoulection.survey.application.dto.result;

import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.domain.entity.SurveyQuestion;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;

import java.util.List;

/**
 * 설문 화면이 그릴 문항·선택지 — {@code GET /api/v1/survey/questions}의 결과.
 *
 * <p>이 엔드포인트가 존재하는 이유가 곧 이 기능의 목적이다: 선택지가 코드가 아니라 데이터가 되었으므로
 * 프론트는 문구를 <b>하드코딩하지 말고 여기서 받아야</b> 관리자의 수정이 화면에 반영된다.
 *
 * <p><b>비활성 선택지는 내려가지 않는다.</b> 반대로 이미 제출된 응답({@code GET /survey/me})에는 비활성 코드가
 * 남아 있을 수 있다 → 프론트가 코드로 조인할 때 <b>매칭 실패를 정상 케이스로</b> 다뤄야 한다.
 */
public record SurveyQuestionsResult(List<Question> questions) {

    /**
     * @param key     문항 식별자({@code survey_question.question_key}). {@code AVOIDANCE}는 제출 요청의
     *                {@code avoidances} 필드와, 그 외는 {@code answers[].questionKey}와 대응한다.
     * @param title   관리자가 수정하는 질문 문구
     * @param tier    {@code "CORE"}(사진 분석 여부와 무관하게 항상 노출) 또는
     *                {@code "PHOTO_SUBSTITUTE"}(사진이 재지 않는 지표일 때만 노출).
     * @param featureKey 이 문항의 답이 들어가는 피부 지표(예: {@code wrinkle_score}). 지표에 연결되지 않은 문항(기피 성분 등)은 {@code null}.
     *                <b>사진이 있는 사용자</b>에게는 {@code PHOTO_SUBSTITUTE} 문항 가운데 {@code featureKey} 가 분석 결과의
     *                {@code trustedCategoryKeys} 에 있는 것만 숨긴다 — 분석기마다 재는 지표가 달라서(자체 모델은 모공·주름·색소뿐)
     *                tier 만으로 통째로 숨기면 블랙헤드·여드름·붉은기를 아무도 묻지 않게 된다.
     * @param options 노출 순서로 정렬된 활성 선택지
     * @param photoCovered 이 문항의 지표를 <b>지금 켜진 비회원 분석기</b>가 사진으로 주는가(어드민 데이터 skin_analyzer_feature, V18).
     *                true 면 사진이 있는 사용자에게 건너뛰어도 되는 문항이다. tier 는 그대로 둔다(옛 앱 호환) —
     *                새 클라이언트는 tier 대신 이 값을 본다.
     */
    public record Question(String key, String title, String tier, String featureKey, List<Option> options,
                           boolean photoCovered) {
    }

    /**
     * <p>⚠️ {@code SurveyOption.value}(추천 계산용 점수)는 <b>의도적으로 담지 않는다</b> — 사용자에게
     * 노출하면 안 되는 값이다. 어드민이 데이터로 보고 고치되, 이 공개 API로는 절대 나가지 않는다.
     *
     * @param code      제출 시 그대로 돌려보낼 안정 키
     * @param label     화면에 보일 문구
     * @param exclusive 단독 선택 항목인가. <b>프론트가 이 플래그로 배타 토글을 구현해야 한다</b> —
     *                  {@code code == "NONE"}으로 하드코딩하면 관리자가 새로 만든 "해당 없음"류 항목에
     *                  규칙이 안 걸려, 화면에서는 함께 골라지는데 제출만 400으로 실패한다.
     */
    public record Option(String code, String label, boolean exclusive) {

        static Option from(SurveyOption o) {
            return new Option(o.code(), o.label(), o.exclusive());
        }
    }

    public static Question question(SurveyQuestion q, SurveyOptionCatalog catalog, boolean photoCovered) {
        return new Question(q.questionKey(), q.title(), q.tier().name(), q.featureKey(),
                catalog.activeOptions().stream().map(Option::from).toList(), photoCovered);
    }
}
