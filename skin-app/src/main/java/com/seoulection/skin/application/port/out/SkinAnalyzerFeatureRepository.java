package com.seoulection.skin.application.port.out;

import java.util.List;

/** 분석기별 "사진만으로 믿어도 되는 지표" 저장소 포트({@code skin_analyzer_feature}, V18). 어드민이 쓰고 여기는 읽는다. */
public interface SkinAnalyzerFeatureRepository {

    /** 이 분석기의 신뢰 지표 키. 행이 없으면 빈 목록. */
    List<String> findTrustedKeys(String analyzer);
}
