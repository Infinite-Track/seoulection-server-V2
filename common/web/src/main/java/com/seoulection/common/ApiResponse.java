package com.seoulection.common;

/**
 * 모든 REST 응답을 감싸는 공통 포맷.
 * 성공: {"success": true, "data": {...}, "error": null}
 * 실패: {"success": false, "data": null, "error": {"code": "...", "message": "..."}}
 */
public record ApiResponse<T>(boolean success, T data, ApiError error) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static <T> T bare(T data) {
        return data;
    }

    public static ApiResponse<Void> fail(String code, String message) {
        return new ApiResponse<>(false, null, new ApiError(code, message));
    }

    public record ApiError(String code, String message) {
    }
}
