package com.seoulection.user.application.dto.command;

/**
 * 회원가입 유스케이스 입력 — application이 소유. 컨트롤러가 presentation의 요청 DTO를 이걸로 번역해
 * 넘긴다(application이 presentation 타입에 의존하지 않도록).
 */
public record SignUpCommand(String email, String password, String nickname) {
}
