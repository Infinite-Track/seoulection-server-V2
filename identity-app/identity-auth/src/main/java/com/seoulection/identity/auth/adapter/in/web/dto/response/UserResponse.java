package com.seoulection.identity.auth.adapter.in.web.dto.response;

import com.seoulection.identity.auth.application.dto.result.UserResult;

/**
 * 사용자 응답(웹 계약). application 결과({@link UserResult})를 웹 표현으로 옮긴다.
 */
public record UserResponse(Long id, String email, String nickname, Integer birthYear, boolean appleAccount) {

    public static UserResponse from(UserResult result) {
        return new UserResponse(result.id(), result.email(), result.nickname(), result.birthYear(),
                result.appleAccount());
    }
}
