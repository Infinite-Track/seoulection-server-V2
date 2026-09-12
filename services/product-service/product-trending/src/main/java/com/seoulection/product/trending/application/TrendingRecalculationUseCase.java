package com.seoulection.product.trending.application;

/** 트렌딩 정책의 활성 버전으로 사용자 홈 노출 스냅샷을 다시 계산한다. */
public interface TrendingRecalculationUseCase {
    void recalculateActivePolicy();
}
