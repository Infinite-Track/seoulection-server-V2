package com.seoulection.skin.adapter.out.storage;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.port.out.SkinImageStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class S3SkinImageStorage implements SkinImageStorage {

    private final S3Client s3;

    @Value("${skin.images.bucket}")
    private String bucket;

    @Override
    public List<StoredImage> store(String requestId, SkinImageSet images) {
        List<StoredImage> stored = new ArrayList<>();
        try {
            put(requestId, "front", images.front(), stored);
            if (images.left() != null) put(requestId, "left", images.left(), stored);
            if (images.right() != null) put(requestId, "right", images.right(), stored);
            return List.copyOf(stored);
        } catch (RuntimeException exception) {
            delete(stored);
            throw exception;
        }
    }

    private void put(String requestId, String pose, byte[] bytes, List<StoredImage> stored) {
        String key = "analysis/%s/%s".formatted(requestId, pose);
        s3.putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType("application/octet-stream")
                        .build(),
                RequestBody.fromBytes(bytes));
        stored.add(new StoredImage(pose, bucket, key));
    }

    @Override
    public void delete(List<StoredImage> images) {
        for (StoredImage image : images) {
            try {
                s3.deleteObject(DeleteObjectRequest.builder()
                        .bucket(image.bucket()).key(image.key()).build());
            } catch (RuntimeException ignored) {
                // 원래 실패를 보존한다. 남은 객체는 bucket lifecycle rule로 정리한다.
            }
        }
    }
}
