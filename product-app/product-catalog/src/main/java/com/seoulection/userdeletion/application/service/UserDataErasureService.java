package com.seoulection.userdeletion.application.service;

import com.seoulection.like.application.port.out.ProductLikeRepository;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.productevent.application.port.out.ProductEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 탈퇴(identity 의 {@code identity.user.deleted.v1})를 받아 이 서비스가 가진 그 사용자의 데이터를 정리한다.
 *
 * <ul>
 *   <li>좋아요 — <b>삭제</b>. 개인의 취향 기록이라 남길 이유가 없다.</li>
 *   <li>행동 기록 — <b>user_id 만 끊는다</b>(V13). 어떤 상품이 얼마나 눌렸나는 집계로 남는다.</li>
 * </ul>
 *
 * <p>둘 다 몇 번 실행해도 결과가 같다(멱등) — 이벤트는 최소 1회 오므로 같은 탈퇴가 두 번 와도 안전하다.
 * 그래서 처리한 eventId 를 따로 기록하지 않는다. 한 트랜잭션이라 둘 중 하나만 정리된 채 남지 않는다
 * (실패하면 리스너가 같은 메시지를 다시 처리한다).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserDataErasureService {

    private final ProductLikeRepository productLikeRepository;
    private final ProductEventRepository productEventRepository;

    @Transactional
    public void eraseUserData(long userId) {
        int likes = productLikeRepository.deleteAllByUser(new UserId(userId));
        int events = productEventRepository.detachUser(userId);
        log.info("탈퇴 회원 데이터 정리: userId={} 좋아요 삭제={} 행동기록 익명화={}", userId, likes, events);
    }
}
