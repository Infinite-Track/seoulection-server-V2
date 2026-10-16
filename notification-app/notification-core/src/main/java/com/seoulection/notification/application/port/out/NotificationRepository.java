package com.seoulection.notification.application.port.out;

import com.seoulection.notification.domain.model.Notification;

import java.util.List;

public interface NotificationRepository {

    /**
     * 같은 사건의 알림을 여러 사용자에게 <b>한 트랜잭션</b>으로 만든다.
     *
     * <p>🔴 중복 판정은 <b>저장소가 문장 안에서</b> 한다({@code ON CONFLICT DO NOTHING}).
     * "있나 보고 없으면 넣기"로 짜면 두 주기가 동시에 돌 때 둘 다 통과한다(#14c와 동형).
     *
     * <p>⚠️ <b>예외를 잡는 방식으로 하지 말 것.</b> {@code @Transactional} 안에서 제약 위반을 catch 해도
     * 트랜잭션은 이미 rollback-only 로 표시되어, 정상 반환해도 커밋 시점에
     * {@code UnexpectedRollbackException} 이 터진다(2026-09-02 실측). 애초에 예외를 안 내는 게 맞다.
     *
     * <p>🔴 <b>여기서 푸시를 보내지 말 것.</b> 외부 발송은 되돌릴 수 없는데 트랜잭션은 되돌아간다 —
     * 롤백되면 "푸시는 갔는데 알림은 없는" 상태가 된다. 발송은 이 트랜잭션 <b>밖</b>에서 한다.
     *
     * @return <b>실제로 생성된</b> 알림만. 이미 있던 것은 빠진다.
     */
    List<Notification> saveAllIfNew(List<Notification> notifications);

    List<Notification> findByUser(Long userId, int limit);

    /** 읽음 처리. 남의 알림을 읽음 처리할 수 없도록 userId 를 함께 받는다. */
    boolean markRead(Long id, Long userId);

    /** 회원 탈퇴 — 이 사용자의 알림을 전부 지운다. 멱등. @return 지운 건수 */
    int deleteAllOf(Long userId);
}
