package com.seoulection.skin.application.service;

import com.seoulection.skin.application.port.out.SkinAnalyzerFeatureRepository;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * 지금 켜진 <b>비회원 분석기</b>({@code skin.guest-analyzer})가 "사진만으로 믿어도 되는 지표" — 어드민 데이터
 * ({@code skin_analyzer_feature}, V18)에서 읽는다.
 *
 * <p>그 분석기의 행이 하나도 없으면 {@link PhotoAnalysisProvider}의 고정 목록으로 떨어진다 — 배포 직후나 시드 전 환경에서
 * 전과 같이 동작하게 하는 안전장치다. 호출마다 읽는다(캐시 없음): 어드민 수정이 다음 요청부터 반영된다.
 *
 * <p>쓰는 곳 — 비회원 사진 추천 입력에서 믿을 지표만 남기기, 그 응답의 trustedCategoryKeys, 문항 조회의 {@code photoCovered}
 * (사진이 있으면 건너뛰어도 되는 문항인가). 회원 리포트는 저장된 provider 꼬리표로 enum 을 그대로 쓴다.
 */
@Service
public class SkinAnalyzerFeatureCatalog {

    private final SkinAnalyzerFeatureRepository repository;
    private final PhotoAnalysisProvider provider;

    public SkinAnalyzerFeatureCatalog(SkinAnalyzerFeatureRepository repository,
                                      @Value("${skin.guest-analyzer}") String guestAnalyzer) {
        this.repository = repository;
        this.provider = PhotoAnalysisProvider.fromCode(guestAnalyzer)
                .orElseThrow(() -> new IllegalStateException(
                        "skin.guest-analyzer(SKIN_GUEST_ANALYZER) 는 mock / ailabtools / model 중 하나여야 한다: " + guestAnalyzer));
    }

    public String analyzerName() {
        return provider.code();
    }

    public List<String> trustedKeys() {
        List<String> fromCode = provider.trustedCategoryKeys();
        List<String> fromData = repository.findTrustedKeys(provider.code());
        if (fromData.isEmpty()) {
            return fromCode;
        }
        // 순서는 코드 목록 순서를 따르고(응답 배열이 배포 전후로 흔들리지 않게), 어드민이 새로 켠 지표는 뒤에 알파벳순.
        return fromData.stream()
                .sorted(Comparator.comparingInt((String k) -> fromCode.contains(k) ? fromCode.indexOf(k) : Integer.MAX_VALUE)
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    public Set<String> trustedKeySet() {
        return Set.copyOf(trustedKeys());
    }

    /** 이 지표를 지금 분석기가 사진으로 주는가. 지표가 없는 문항(null)은 false. */
    public boolean coversByPhoto(String featureKey) {
        return featureKey != null && trustedKeySet().contains(featureKey);
    }
}
