package com.seoulection.survey.domain.entity;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * 사용자가 문항 하나에 낸 답 — <b>순수 도메인 엔티티</b>(영속 기술 무의존).
 *
 * <p>사용자당 문항 수만큼 존재한다({@code userId + questionKey}가 자연 키, 저장소 쪽에서 관리).
 * 옛 {@code SurveyResponse}는 사용자당 1행에 {@code avoidances}/{@code concerns} 두 컬럼을 고정으로 뒀는데,
 * 문항이 2개에서 여러 개로 늘어나면서 "문항마다 컬럼 하나" 방식이 더는 안 맞아 이 구조로 바꿨다 — 문항이
 * 앞으로 더 늘어나도(관리자가 추가하거나 A/B 그룹별로) 스키마 변경이 필요 없다.
 *
 * <p><b>답은 선택지 {@code code} 문자열이다.</b> 그 코드가 실재하는가·비활성은 아닌가·단독 선택 규칙을
 * 지켰는가는 이 엔티티가 판단할 수 없다 — 선택지 마스터를 봐야 알 수 있는 사실이라
 * {@link com.seoulection.survey.domain.vo.SurveyOptionCatalog}가 정규화 단계에서 검증한다.
 * 여기서는 <b>순서를 훼손하지 않는 중복 제거</b>만 한다(방어).
 *
 * @param questionKey 어느 문항에 대한 답인가.
 * @param codes       선택한 옵션 코드. 카탈로그 노출 순서. 빈 목록 허용(문항에 답하지 않음).
 * @param answeredAt  이 문항에 답한 시각.
 */
public record SurveyAnswer(
        String questionKey,
        List<String> codes,
        Instant answeredAt
) {

    public static SurveyAnswer of(String questionKey, Collection<String> codes, Instant answeredAt) {
        return new SurveyAnswer(questionKey, distinct(codes), answeredAt);
    }

    /** {@code Set.copyOf}를 쓰지 않는 이유: 순서를 보장하지 않는다. 여기서 순서는 계약이다. */
    private static List<String> distinct(Collection<String> codes) {
        return codes.stream().distinct().toList();
    }
}
