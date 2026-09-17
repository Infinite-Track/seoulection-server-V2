package com.seoulection.identity.auth.adapter.in.web.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

/**
 * 구글 로그인 요청 — 프론트가 구글에서 받은 <b>ID 토큰</b>을 그대로 보낸다.
 *
 * <p><b>가입 정보 두 개는 선택값이다</b> — 이미 계정이 있는 사람은 보내지 않는다.
 * 처음 온 계정인데 값이 없으면 서버가 {@code SIGNUP_INFO_REQUIRED}(400)로 알려주고,
 * 클라이언트는 그때만 입력 화면을 띄워 같은 ID 토큰으로 다시 부른다.
 * 이렇게 하지 않으면 <b>재방문자에게도 매번 출생연도를 묻게 된다</b>(신규 여부를 클라이언트가 알 수 없으므로).
 *
 * @param ageOver14 {@code Boolean}(래퍼)이어야 한다. primitive면 누락이 조용히 {@code false}가 되어
 *                  "안 보냄"과 "거부함"을 구분할 수 없다 — 전자는 재방문자의 정상 경로이고
 *                  후자는 400이어야 하므로 이 구분이 무너지면 안 된다.
 */
public record GoogleLoginRequest(
        @NotBlank(message = "An ID token is required.")
        String idToken,

        // ⚠️ @NotNull을 일부러 뺐다 — 재방문자는 이 값을 보내지 않는다(위 javadoc 참조).
        //    @AssertTrue는 null을 통과시키고 false만 막는다. 여기서는 그 성질이 정확히 필요하다:
        //    "안 보냄"(재방문자) 통과, "거부함"(false) 400.
        //    ⚠️ 그래서 <b>누락은 여기서 안 걸린다</b> — 신규 가입에 필요한지는 서비스가 판정한다
        //       (없으면 SIGNUP_INFO_REQUIRED). 이 둘을 한쪽에만 두면 재방문자가 막히거나
        //       가입이 동의 기록 없이 통과한다.
        @AssertTrue(message = "You must be 14 or older to sign up.")
        Boolean ageOver14,

        Integer birthYear
) {
}
