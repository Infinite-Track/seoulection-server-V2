package com.seoulection.identity.auth.application.port.out;

import java.time.Instant;

/**
 * "이 사용자가 탈퇴했다"를 다른 서비스에 알릴 기록 — auth 가 <b>정의</b>하고 identity-core 가 <b>구현</b>한다(outbox).
 *
 * <p>🔴 구현은 <b>호출자의 트랜잭션 안에서</b> 기록만 해야 한다. 여기서 Kafka 를 직접 부르면
 * "탈퇴는 롤백됐는데 이벤트는 나갔다" 또는 "탈퇴는 커밋됐는데 이벤트는 유실됐다"가 생긴다(likely-mistakes #35).
 * 실제 발행은 커밋 뒤 릴레이가 따로 한다.
 */
public interface UserWithdrawalEvents {

    void recordWithdrawn(Long userId, Instant withdrawnAt);
}
