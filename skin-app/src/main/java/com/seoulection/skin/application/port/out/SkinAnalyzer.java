package com.seoulection.skin.application.port.out;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;

/**
 * 피부 분석기. 사진 묶음(정면 + 선택 좌·우 측면)을 받아 분석 결과를 반환한다.
 *
 * <p><b>추상화 의도:</b> 입력을 {@link SkinImageSet}(바이트 묶음)으로 고정해 "이미지를 어떻게 받았는지"
 * (현재는 백엔드가 직접 MultipartFile 수신, 추후엔 프론트가 올린 URL을 백엔드가 내려받음)와 무관하게 동작한다.
 * 구현체(어댑터)만 교체하면 분석 소스를 바꿀 수 있다 — 환경변수 {@code SKIN_ANALYZER}로 고른다({@code SkinAnalyzerConfiguration}):
 * <ul>
 *   <li>{@code mock} — 외부 호출 없는 가짜 분석기(기본값, 로컬·테스트)</li>
 *   <li>{@code ailabtools} — AILabTools Skin Analyze Pro</li>
 * </ul>
 * 자체 모델은 이 포트로 들어오지 않는다 — Kafka 워커라서 비동기 요청·완료 이벤트로 오간다.
 *
 * <p>측면 사진이 없는 묶음(정면 1장)도 반드시 처리해야 한다 — 갤러리 업로드와 구버전 앱이 1장만 보낸다.
 *
 * <p>반환은 {@link SkinAnalysisResult}: 가공 리포트(분석기가 주는 지표만) + 보관용 원본(있으면). 저장은 서비스가 담당한다.
 */
public interface SkinAnalyzer {

    SkinAnalysisResult analyze(SkinImageSet images);
}
