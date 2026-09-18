package com.seoulection.identity.user.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.identity.user.adapter.in.web.dto.request.UpdateNicknameRequest;
import com.seoulection.identity.user.adapter.in.web.dto.response.UserProfileResponse;
import com.seoulection.identity.user.application.port.in.GetMyProfileUseCase;
import com.seoulection.identity.user.application.port.in.UpdateNicknameUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 정보 조회·닉네임 변경 — <b>보호 엔드포인트</b>(SecurityConfig 기본값 {@code anyRequest().authenticated()}).
 *
 * <p>대상 사용자는 경로 변수가 아니라 <b>토큰에서</b> 온다 — {@code /me} 는 남의 id 를 넣는 공격면 자체가 없다.
 *
 * <p>⚠️ 같은 {@code /api/v1/users/me} 아래의 비밀번호 변경·탈퇴는 identity-auth 의 {@code AccountController} 에 있다.
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserProfileController {

    private final GetMyProfileUseCase getMyProfile;
    private final UpdateNicknameUseCase updateNickname;

    @GetMapping("/me")
    public UserProfileResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.bare(UserProfileResponse.from(getMyProfile.findMe(user.userId())));
    }

    @PatchMapping("/me")
    public UserProfileResponse updateNickname(@Valid @RequestBody UpdateNicknameRequest request,
                                              @AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.bare(UserProfileResponse.from(
                updateNickname.updateNickname(user.userId(), request.nickname())));
    }
}
