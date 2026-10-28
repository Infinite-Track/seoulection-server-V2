package com.seoulection.skin.application.dto.result;

import java.time.Instant;
import java.util.List;

/** 브라우저가 얼굴 사진 3장을 private S3에 직접 올릴 수 있도록 발급한 짧은 수명의 업로드 정보. */
public record SkinImageUploadResult(String uploadId, Instant expiresAt, List<UploadTarget> uploads) {

    public record UploadTarget(String pose, String uploadUrl, String contentType) { }
}
