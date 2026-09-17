package com.seoulection.identity.legal.application.port.out;

import com.seoulection.identity.legal.domain.model.ConsentSource;
import com.seoulection.identity.legal.domain.model.ConsentType;
import com.seoulection.identity.legal.domain.model.UserConsent;
import java.time.Instant;
import java.util.List;

public interface UserConsentRepository {

    /**
     * 동의를 기록한다. 같은 (사용자, 항목, 문서 버전) 행이 이미 있으면 그 행을 되살린다
     * ({@code withdrawn_at = null}, {@code accepted_at} 갱신) — 철회 후 재동의도 이 경로다.
     */
    void accept(Long userId, ConsentType type, String documentVersion,
                Instant acceptedAt, ConsentSource source);

    List<UserConsent> findActiveByUserId(Long userId);

    /**
     * 해당 항목의 <b>살아 있는</b> 동의를 버전과 무관하게 전부 철회한다. 행은 지우지 않는다(동의는 기록이 목적).
     *
     * @return 철회된 행 수. 0 이면 이미 철회됐거나 동의한 적이 없다(호출자는 오류로 보지 않는다).
     */
    int withdraw(Long userId, ConsentType type, Instant withdrawnAt);

    /**
     * 주어진 항목·문서 버전의 동의가 살아 있고, <b>탈퇴하지 않은</b> 사용자의 id 를 오름차순으로.
     */
    List<Long> findActiveUserIdsConsentedTo(ConsentType type, String documentVersion);
}
