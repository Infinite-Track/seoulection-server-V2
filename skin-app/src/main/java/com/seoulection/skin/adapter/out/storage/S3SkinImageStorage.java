package com.seoulection.skin.adapter.out.storage;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.port.out.SkinImageStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class S3SkinImageStorage implements SkinImageStorage {

    private final S3Client s3;
    private final S3Presigner presigner;

    private static final String DIRECT_UPLOAD_CONTENT_TYPE = "image/jpeg";
    private static final List<String> REQUIRED_POSES = List.of("front", "left", "right");

    @Value("${skin.images.bucket}")
    private String bucket;

    @Value("${skin.images.presign-expiry:10m}")
    private Duration presignExpiry;

    @Value("${skin.images.max-bytes:10485760}")
    private long maxBytes;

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
    public UploadReservation prepareUpload(Long userId) {
        String uploadId = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(presignExpiry);
        List<UploadTarget> uploads = REQUIRED_POSES.stream()
                .map(pose -> presign(userId, uploadId, pose))
                .toList();
        return new UploadReservation(uploadId, expiresAt, uploads);
    }

    private UploadTarget presign(Long userId, String uploadId, String pose) {
        var objectRequest = PutObjectRequest.builder()
                .bucket(bucket)
                .key(directUploadKey(userId, uploadId, pose))
                .contentType(DIRECT_UPLOAD_CONTENT_TYPE)
                .build();
        var request = PutObjectPresignRequest.builder()
                .signatureDuration(presignExpiry)
                .putObjectRequest(objectRequest)
                .build();
        return new UploadTarget(
                pose,
                presigner.presignPutObject(request).url().toString(),
                DIRECT_UPLOAD_CONTENT_TYPE);
    }

    @Override
    public List<StoredImage> confirmUpload(Long userId, String uploadId) {
        // key를 클라이언트에게서 받지 않고 로그인 사용자와 UUID로 다시 만든다. 따라서 다른 사용자의 사진이나
        // 버킷의 임의 객체를 분석 요청에 끼워 넣을 수 없다.
        String canonicalUploadId;
        try {
            canonicalUploadId = UUID.fromString(uploadId).toString();
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid skin image upload id.");
        }

        List<StoredImage> uploaded = new ArrayList<>();
        for (String pose : REQUIRED_POSES) {
            String key = directUploadKey(userId, canonicalUploadId, pose);
            var head = headUploadedObject(key);
            if (head.contentLength() == null || head.contentLength() <= 0 || head.contentLength() > maxBytes) {
                throw new IllegalArgumentException("Each skin image must be between 1 byte and " + maxBytes + " bytes.");
            }
            if (!DIRECT_UPLOAD_CONTENT_TYPE.equalsIgnoreCase(head.contentType())) {
                throw new IllegalArgumentException("Only JPEG skin images can be uploaded.");
            }
            uploaded.add(new StoredImage(pose, bucket, key));
        }
        return List.copyOf(uploaded);
    }

    private software.amazon.awssdk.services.s3.model.HeadObjectResponse headUploadedObject(String key) {
        try {
            return s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                throw new IllegalArgumentException("Please upload all three skin images before requesting analysis.");
            }
            throw exception;
        }
    }

    private String directUploadKey(Long userId, String uploadId, String pose) {
        return "analysis/users/%s/uploads/%s/%s".formatted(userId, uploadId, pose);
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
