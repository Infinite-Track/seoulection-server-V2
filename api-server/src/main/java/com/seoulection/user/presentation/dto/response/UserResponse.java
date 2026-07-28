package com.seoulection.user.presentation.dto.response;

import com.seoulection.user.application.dto.result.UserResult;

/**
 * 사용자 응답(웹 계약). application 결과({@link UserResult})를 웹 표현으로 옮긴다.
 */
public record UserResponse(Long id, String email, String nickname, Integer birthYear) {

    public static UserResponse from(UserResult result) {
        return new UserResponse(result.id(), result.email(), result.nickname(), result.birthYear());
    }
}
