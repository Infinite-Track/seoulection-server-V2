package com.seoulection.identity.legal.adapter.in.web.dto;

import com.seoulection.identity.legal.domain.model.ConsentType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

/**
 * 동의 기록 요청. 필수 항목을 전부 보내라고 강제하지 않는다 — 선택 항목(알림 수신)만 따로 보낼 수 있어야 한다.
 *
 * <p>⚠️ 원소의 {@code @NotNull}: {@code {"items":[null]}} 이 검증을 통과하면 서비스에서 버전 조회가 null 로 터져 500 이 된다.
 */
public record ConsentAcceptRequest(
        @NotEmpty(message = "Please select at least one consent item.")
        Set<@NotNull(message = "Consent items can't be empty.") ConsentType> items
) {
}
