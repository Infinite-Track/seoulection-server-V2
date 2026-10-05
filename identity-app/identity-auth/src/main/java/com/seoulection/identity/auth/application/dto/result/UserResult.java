package com.seoulection.identity.auth.application.dto.result;

import com.seoulection.identity.auth.domain.model.UserAccount;

/**
 * 사용자 유스케이스 결과 — application이 소유. 비밀번호 같은 민감 필드는 담지 않는다.
 * presentation의 응답 DTO는 이걸 다시 매핑한다.
 */
public record UserResult(Long id, String email, String nickname, Integer birthYear, boolean appleAccount) {

    public UserResult(Long id, String email, String nickname, Integer birthYear) {
        this(id, email, nickname, birthYear, false);
    }

    public static UserResult from(UserAccount user) {
        return new UserResult(user.id(), user.email(), user.nickname(), user.birthYear(), user.isAppleAccount());
    }
}
