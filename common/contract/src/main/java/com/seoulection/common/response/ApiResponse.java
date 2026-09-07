package com.seoulection.common.response;

/** 모든 서비스가 외부에 반환하는 공통 응답 계약. */
public record ApiResponse<T>(boolean success, T data, ApiError error) {
    public static <T> ApiResponse<T> ok(T data) { return new ApiResponse<>(true, data, null); }
    public static <T> T bare(T data) { return data; }
    public static ApiResponse<Void> fail(String code, String message) {
        return new ApiResponse<>(false, null, new ApiError(code, message));
    }
    public record ApiError(String code, String message) {}
}
