package com.seoulection.skin.application.port.out;

import com.seoulection.skin.application.dto.result.SkinAnalysisResult;

/**
 * 피부 분석기. 셀카 이미지 바이트를 받아 분석 결과를 반환한다.
 *
 * <p><b>추상화 의도:</b> 입력을 {@code byte[]}로 고정해 "이미지를 어떻게 받았는지"(현재는 백엔드가
 * 직접 MultipartFile 수신, 추후엔 프론트가 올린 URL을 백엔드가 내려받음)와 무관하게 동작한다.
 * 구현체(어댑터)만 교체하면 분석 소스를 바꿀 수 있다.
 * (현재: {@code infrastructure.analyzer.MockSkinAnalyzer} → 실연동: {@code ...ailabtools.AiLabToolsSkinAnalyzer})
 *
 * <p>반환은 {@link SkinAnalysisResult}: 가공 리포트 + 보관용 원본(있으면). 저장은 서비스가 담당한다.
 */
public interface SkinAnalyzer {

    SkinAnalysisResult analyze(byte[] imageData);
}
