package com.seoulection.notification.domain.repository;

import com.seoulection.notification.domain.entity.DeviceRegistration;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface DeviceRegistrationRepository {

    /** 같은 기기 토큰이 다시 오면 되살린다 — 앱을 지웠다 다시 깔면 같은 토큰이 올 수 있다. */
    DeviceRegistration register(Long userId, DeviceRegistration registration);

    /** 살아 있는 등록만. 발송 대상은 이걸로 정한다. */
    List<DeviceRegistration> activeOf(Long userId);

    /**
     * 여러 사용자의 기기를 <b>한 번에</b> 읽는다.
     *
     * <p>⚠️ 발송 단계에서 사용자마다 {@link #activeOf(Long)} 를 부르면 N 번 쿼리가 된다.
     * 사용자가 수천 명이면 그게 발송보다 오래 걸린다.
     */
    Map<Long, List<DeviceRegistration>> activeOf(Collection<Long> userIds);

    /** 제공자가 "이 토큰 죽었다"고 알려줬을 때. 지우지 않고 시각을 남긴다. */
    void revoke(Long registrationId);
}
