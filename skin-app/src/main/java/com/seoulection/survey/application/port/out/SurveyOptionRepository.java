package com.seoulection.survey.application.port.out;

import com.seoulection.survey.domain.vo.SurveyOptionCatalog;

import java.util.Collection;
import java.util.Map;

/**
 * 선택지 마스터 조회 <b>포트</b>. 구현은 {@code infrastructure.persistence.jpa.SurveyOptionRepositoryImpl}.
 *
 * <p>api-server는 이 테이블을 <b>읽기만</b> 한다 — 쓰기는 관리자 서버(seoulection-admin)의 몫이다.
 * 그래서 포트에 저장 메서드를 두지 않는다(있으면 언젠가 쓰인다).
 */
public interface SurveyOptionRepository {

    /**
     * 여러 문항의 선택지를 한 번에 읽는다. 요청한 키는 선택지가 없어도 빈 카탈로그로 결과에 포함한다.
     *
     * <p>화면 조회·제출 검증·추천 계산은 필요한 키를 먼저 모아 이 메서드로 한 번에 읽는다. 단건 조회 포트를
     * 따로 두지 않아 반복문 안에서 호출하면서 문항 수만큼 SQL을 만드는 경로를 막는다.
     */
    Map<String, SurveyOptionCatalog> findCatalogs(Collection<String> questionKeys);
}
