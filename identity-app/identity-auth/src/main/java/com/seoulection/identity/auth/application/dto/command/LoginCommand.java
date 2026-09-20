package com.seoulection.identity.auth.application.dto.command;

/**
 * 로그인 유스케이스 입력 — application이 소유.
 */
public record LoginCommand(String email, String password) {
}
