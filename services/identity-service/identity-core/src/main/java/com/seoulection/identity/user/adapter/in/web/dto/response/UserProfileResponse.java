package com.seoulection.identity.user.adapter.in.web.dto.response;

import com.seoulection.identity.user.application.dto.UserProfileResult;

/**
 * 🔴 JSON 모양은 auth 의 {@code UserResponse}(가입·로그인 응답)와 <b>같아야 한다</b> — 둘 다 프론트의 같은 사용자 타입으로 읽힌다.
 * 한쪽에 필드를 추가하면 다른 쪽도 같이 고칠 것.
 */
public record UserProfileResponse(Long id, String email, String nickname, Integer birthYear) {

    public static UserProfileResponse from(UserProfileResult result) {
        return new UserProfileResponse(result.id(), result.email(), result.nickname(), result.birthYear());
    }
}
