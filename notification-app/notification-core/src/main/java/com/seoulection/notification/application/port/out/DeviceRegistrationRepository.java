package com.seoulection.notification.application.port.out;

import com.seoulection.notification.domain.model.DeviceRegistration;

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

    /**
     * 사용자가 스스로 기기를 해제한다(로그아웃·알림 끄기).
     *
     * <p>🔴 <b>본인 소유이고 살아 있는 등록만</b> 해제한다. 남의 토큰을 넣어도 아무 일도 일어나지 않아야 한다 —
     * 기기 토큰은 클라이언트가 보내는 값이라 남의 것을 알아낼 수 있다고 가정한다.
     * 지우지 않고 {@code revokedAt} 을 남긴다({@link #revoke(Long)} 와 같은 이유).
     *
     * @return 실제로 해제했으면 true. 없음·남의 것·이미 해제는 false(호출자는 구분해 알리지 않는다).
     */
    boolean revokeOwned(Long userId, String deviceToken);

    /**
     * 회원 탈퇴 — 이 사용자의 기기 등록을 <b>행째 지운다</b>(해제 시각만 남기는 {@link #revoke(Long)} 와 다르다).
     * 기기 토큰은 그 사람의 단말을 가리키는 개인 정보다. 멱등. @return 지운 건수
     */
    int deleteAllOf(Long userId);
}
