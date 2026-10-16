package com.seoulection.skin.application.port.out;

import com.seoulection.skin.application.dto.command.SkinImageSet;

import java.util.List;

public interface SkinImageStorage {
    List<StoredImage> store(String requestId, SkinImageSet images);
    void delete(List<StoredImage> images);

    record StoredImage(String pose, String bucket, String key) { }
}
