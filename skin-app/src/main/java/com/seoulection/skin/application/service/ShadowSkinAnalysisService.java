package com.seoulection.skin.application.service;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 그림자 분석 — 비교용 분석기를 <b>결과에 영향 없이</b> 같은 사진으로 한 번 더 부르고 원문만 Mongo 에 남긴다.
 *
 * <p>자체 모델로 전환하는 동안 AILabTools 결과를 나란히 쌓기 위한 것이다. 리포트는 만들지 않고 사용자에게도 보이지 않는다.
 * 같은 요청의 모델 원문과는 {@code requestId} 로 묶인다. 비교가 끝나 {@code skin.shadow-analyzer} 를 비우면 아무것도 안 한다.
 *
 * <p>요청 스레드를 붙잡지 않도록 백그라운드로 돌리고, 실패는 로그만 남긴다 — 비교 자료가 한 건 빠지는 것이
 * 사용자의 분석 요청을 실패시키는 것보다 낫다. 횟수 한도는 주 분석에서 이미 셌으므로 여기서는 세지 않는다.
 */
@Slf4j
@Service
public class ShadowSkinAnalysisService {

    private final Optional<SkinAnalyzer> shadowAnalyzer;
    private final SkinAnalysisRawRepository rawRepository;
    private final TaskExecutor executor;

    public ShadowSkinAnalysisService(@Qualifier(SkinAnalyzerConfiguration.SHADOW_ANALYZER) Optional<SkinAnalyzer> shadowAnalyzer,
                                     SkinAnalysisRawRepository rawRepository,
                                     @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.shadowAnalyzer = shadowAnalyzer;
        this.rawRepository = rawRepository;
        this.executor = executor;
    }

    /** 그림자 분석기가 설정돼 있으면 백그라운드로 분석을 예약한다. 없으면 아무것도 하지 않는다. */
    public void submit(String requestId, SkinImageSet images) {
        shadowAnalyzer.ifPresent(analyzer -> executor.execute(() -> run(analyzer, requestId, images)));
    }

    void run(SkinAnalyzer analyzer, String requestId, SkinImageSet images) {
        try {
            SkinAnalysisResult result = analyzer.analyze(images);
            if (result.rawResponse() == null) {
                return; // 원본이 없는 분석기(Mock)는 남길 것이 없다
            }
            rawRepository.save(new SkinAnalysisRaw(null, result.provider(), null, requestId,
                    result.analyzedAt(), result.rawResponse(), images.poses()));
        } catch (RuntimeException e) {
            log.warn("그림자 분석 실패(비교 자료만 빠진다): requestId={}", requestId, e);
        }
    }
}
