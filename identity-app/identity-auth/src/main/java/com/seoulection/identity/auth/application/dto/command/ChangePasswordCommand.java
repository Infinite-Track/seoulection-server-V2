package com.seoulection.identity.auth.application.dto.command;

/**
 * 비밀번호 변경 요청 — application이 소유하는 command DTO(웹 타입 무의존).
 *
 * <p>{@code currentPassword}를 다시 받는 이유: 액세스 토큰만으로 비밀번호를 바꾸게 하면,
 * 잠깐 자리를 비운 사이 열린 화면을 만진 사람이 <b>계정을 통째로 빼앗을 수 있다.</b>
 * 토큰은 "이 기기가 로그인돼 있다"는 증거일 뿐 "지금 그 사람 본인이다"는 증거가 아니다.
 */
public record ChangePasswordCommand(String currentPassword, String newPassword) {
}
