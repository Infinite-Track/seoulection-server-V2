package com.seoulection.survey.domain.entity;

import com.seoulection.survey.domain.enums.AvoidanceFlag;
import com.seoulection.survey.domain.enums.SkinConcern;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 한 사용자의 최신 설문 응답 — <b>순수 도메인 엔티티</b>(영속 기술 무의존).
 *
 * <p>사용자당 1건만 유지한다({@code userId} 자연 키). JPA/jsonb 매핑 같은 영속 관심사는 이 클래스가 모른다 —
 * {@code infrastructure.persistence.jpa.SurveyResponseJpaEntity}가 도메인↔영속 변환을 담당한다.
 *
 * @param userId      로그인 사용자(users.id). 로그인 필수라 not null.
 * @param avoidances  회피 성분/상태. 불변 {@code EnumSet}(선언 순서). 빈 집합 허용. {@code NONE}이 있으면 그것만 허용.
 * @param concerns    피부 고민. 불변 {@code EnumSet}(선언 순서). 빈 집합 허용.
 * @param submittedAt 제출 시각. not null.
 */
public record SurveyResponse(
        Long userId,
        Set<AvoidanceFlag> avoidances,
        Set<SkinConcern> concerns,
        Instant submittedAt
) {

    /**
     * 설문 응답을 만든다. 입력 컬렉션을 {@link EnumSet}으로 정규화해 <b>중복 제거 + 선언 순서 정렬</b>(결정성)하고,
     * 불변 집합으로 노출한다.
     *
     * @throws IllegalArgumentException {@code avoidances}에 {@code NONE}과 다른 항목이 함께 있으면(모순).
     *         전역 핸들러가 이를 400으로 변환한다.
     */
    public static SurveyResponse of(Long userId,
                                    Collection<AvoidanceFlag> avoidances,
                                    Collection<SkinConcern> concerns,
                                    Instant submittedAt) {
        EnumSet<AvoidanceFlag> normalizedAvoidances = avoidances.isEmpty()
                ? EnumSet.noneOf(AvoidanceFlag.class)
                : EnumSet.copyOf(avoidances);
        if (normalizedAvoidances.contains(AvoidanceFlag.NONE) && normalizedAvoidances.size() > 1) {
            throw new IllegalArgumentException("‘해당 없음’은 다른 항목과 함께 선택할 수 없습니다.");
        }
        EnumSet<SkinConcern> normalizedConcerns = concerns.isEmpty()
                ? EnumSet.noneOf(SkinConcern.class)
                : EnumSet.copyOf(concerns);
        // EnumSet은 선언 순서로 반복 → unmodifiableSet으로 감싸도 그 순서가 유지된다(Set.copyOf는 순서 미보장이라 쓰지 않음).
        return new SurveyResponse(userId,
                Collections.unmodifiableSet(normalizedAvoidances),
                Collections.unmodifiableSet(normalizedConcerns),
                submittedAt);
    }
}
