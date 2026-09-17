package com.seoulection.identity.user.application.port.in;

import com.seoulection.identity.user.application.dto.UserProfileResult;

/** 닉네임 변경. 이메일·비밀번호는 건드리지 않는다. */
public interface UpdateNicknameUseCase {

    UserProfileResult updateNickname(Long userId, String nickname);
}
