package com.seoulection.identity.user.application.dto;

import com.seoulection.identity.user.domain.model.User;

/** 내 정보. 비밀번호 해시·동의 시각은 싣지 않는다. */
public record UserProfileResult(Long id, String email, String nickname, Integer birthYear, boolean appleAccount) {

    public static UserProfileResult from(User user) {
        return new UserProfileResult(user.id(), user.email(), user.nickname(), user.birthYear(),
                user.isAppleAccount());
    }
}
