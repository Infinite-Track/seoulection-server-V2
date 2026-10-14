package com.seoulection.identity.outbox.application.port.out;

import com.seoulection.identity.outbox.domain.model.OutboxEntry;
import com.seoulection.identity.outbox.domain.model.PendingMessage;

import java.time.Instant;
import java.util.List;

public interface OutboxRepository {

    /** 🔴 호출자의 트랜잭션에 참여해야 한다 — 그래야 업무 변경과 함께 커밋·롤백된다. */
    void append(OutboxEntry entry);

    /**
     * 미발행 메시지를 오래된 순으로 최대 {@code limit} 건 <b>잠그며</b> 가져온다. 다른 인스턴스가 이미 잠근 행은 건너뛴다.
     * 트랜잭션 안에서 불러야 잠금이 유지된다.
     */
    List<PendingMessage> lockPending(int limit);

    void markPublished(long id, Instant publishedAt);

    void markFailed(long id, String error);
}
