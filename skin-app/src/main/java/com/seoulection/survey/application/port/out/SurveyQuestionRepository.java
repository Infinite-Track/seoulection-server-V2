package com.seoulection.survey.application.port.out;

import com.seoulection.survey.domain.entity.SurveyQuestion;

import java.util.List;

/**
 * 문항 마스터 조회 <b>포트</b>. api-server는 읽기 전용(쓰기는 관리자 서버).
 */
public interface SurveyQuestionRepository {

    /** 노출 순서({@code sortOrder})로 정렬된 전체 문항. */
    List<SurveyQuestion> findAllOrdered();
}
