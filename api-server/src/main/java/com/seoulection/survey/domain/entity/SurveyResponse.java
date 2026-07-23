package com.seoulection.survey.domain.entity;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * 한 사용자의 최신 설문 응답 — <b>순수 도메인 엔티티</b>(영속 기술 무의존).
 *
 * <p>사용자당 1건만 유지한다({@code userId} 자연 키). JPA/jsonb 매핑 같은 영속 관심사는 이 클래스가 모른다 —
 * {@code infrastructure.persistence.jpa.SurveyResponseJpaEntity}가 도메인↔영속 변환을 담당한다.
 *
 * <p><b>답변은 선택지 {@code code} 문자열이다</b>(옛 {@code AvoidanceFlag}/{@code SkinConcern} enum을 대체).
 * "그 코드가 실재하는가·비활성은 아닌가·단독 선택 규칙을 지켰는가"는 이 엔티티가 판단할 수 없다 —
 * 선택지 마스터를 봐야 알 수 있는 사실이라 {@link com.seoulection.survey.domain.vo.SurveyOptionCatalog}가
 * 정규화 단계에서 검증한다. 여기서는 <b>순서를 훼손하지 않는 중복 제거</b>만 한다(방어).
 *
 * @param userId      로그인 사용자(users.id). 로그인 필수라 not null.
 * @param avoidances  회피 성분/상태 코드. 카탈로그 노출 순서. 빈 목록 허용.
 * @param concerns    피부 고민 코드. 카탈로그 노출 순서. 빈 목록 허용.
 * @param submittedAt 제출 시각. not null.
 */
public record SurveyResponse(
        Long userId,
        List<String> avoidances,
        List<String> concerns,
        Instant submittedAt
) {

    public static SurveyResponse of(Long userId,
                                    Collection<String> avoidances,
                                    Collection<String> concerns,
                                    Instant submittedAt) {
        return new SurveyResponse(userId, distinct(avoidances), distinct(concerns), submittedAt);
    }

    /** {@code Set.copyOf}를 쓰지 않는 이유: 순서를 보장하지 않는다. 여기서 순서는 계약이다. */
    private static List<String> distinct(Collection<String> codes) {
        return codes.stream().distinct().toList();
    }
}
