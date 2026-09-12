package com.seoulection.product.trending.scheduler;

import com.seoulection.product.trending.application.TrendingRecalculationUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 실제 계산 구현이 준비된 환경에서만 활성화되는 매일 정오 스케줄러 골격. */
@Component
@ConditionalOnProperty(name = "trending.scheduler.enabled", havingValue = "true")
public class TrendingRecalculationScheduler {
    private final TrendingRecalculationUseCase useCase;

    public TrendingRecalculationScheduler(TrendingRecalculationUseCase useCase) {
        this.useCase = useCase;
    }

    @Scheduled(cron = "${trending.scheduler.cron:0 0 12 * * *}", zone = "${trending.scheduler.zone:Asia/Seoul}")
    public void recalculate() {
        useCase.recalculateActivePolicy();
    }
}
