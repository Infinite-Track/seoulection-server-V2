package com.seoulection.identity.user.application.port.in;

import com.seoulection.identity.user.application.dto.UserProfileResult;

/** 내 정보 조회. 토큰은 유효한데 사용자 행이 없으면(탈퇴 등) 401 — 재로그인을 요구한다. */
public interface GetMyProfileUseCase {

    UserProfileResult findMe(Long userId);
}
