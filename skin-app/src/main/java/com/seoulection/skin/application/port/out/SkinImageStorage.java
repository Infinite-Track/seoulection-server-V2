package com.seoulection.skin.application.port.out;

import com.seoulection.skin.application.dto.command.SkinImageSet;

import java.time.Instant;
import java.util.List;

public interface SkinImageStorage {
    List<StoredImage> store(String requestId, SkinImageSet images);
    UploadReservation prepareUpload(Long userId);
    List<StoredImage> confirmUpload(Long userId, String uploadId);
    void delete(List<StoredImage> images);

    record StoredImage(String pose, String bucket, String key) { }
    record UploadTarget(String pose, String uploadUrl, String contentType) { }
    record UploadReservation(String uploadId, Instant expiresAt, List<UploadTarget> uploads) { }
}
