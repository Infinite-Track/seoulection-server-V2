package com.seoulection.survey.domain.repository;

import com.seoulection.survey.domain.enums.SurveyQuestionKey;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;

/**
 * 선택지 마스터 조회 <b>포트</b>. 구현은 {@code infrastructure.persistence.jpa.SurveyOptionRepositoryImpl}.
 *
 * <p>api-server는 이 테이블을 <b>읽기만</b> 한다 — 쓰기는 관리자 서버(seoulection-admin)의 몫이다.
 * 그래서 포트에 저장 메서드를 두지 않는다(있으면 언젠가 쓰인다).
 */
public interface SurveyOptionRepository {

    /** 문항 하나의 선택지 전부(비활성 포함 — 활성 필터는 카탈로그가 한다). */
    SurveyOptionCatalog findCatalog(SurveyQuestionKey questionKey);
}
