package com.seoulection.identity.user.application.service;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.identity.user.application.dto.UserProfileResult;
import com.seoulection.identity.user.application.port.in.GetMyProfileUseCase;
import com.seoulection.identity.user.application.port.in.UpdateNicknameUseCase;
import com.seoulection.identity.user.application.port.out.UserRepository;
import com.seoulection.identity.user.domain.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 내 프로필 — 토큰·자격증명과 무관한 사용자 기능.
 *
 * <p>2026-09-17 identity-auth 의 {@code UserService} 에서 옮겨 왔다. 비밀번호 변경·탈퇴는 토큰 무효화가
 * 따라와야 하므로 auth 에 남았다.
 */
@Service
@RequiredArgsConstructor
public class UserProfileService implements GetMyProfileUseCase, UpdateNicknameUseCase {

    private final UserRepository userRepository;

    @Override
    public UserProfileResult findMe(Long userId) {
        return UserProfileResult.from(require(userId));
    }

    @Override
    public UserProfileResult updateNickname(Long userId, String nickname) {
        return UserProfileResult.from(userRepository.save(require(userId).withNickname(nickname)));
    }

    /**
     * 토큰은 유효한데 사용자 행이 없다 = 탈퇴했거나 데이터가 어긋난 상태.
     * 이 토큰으로는 더 할 수 있는 게 없으므로 재로그인을 요구한다(401).
     */
    private User require(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UnauthenticatedException("Please sign in to continue."));
    }
}
