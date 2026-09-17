package com.seoulection.notification.infrastructure.push.fcm;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 테스트용 서비스 계정 키 파일. 실제 Firebase 파일과 같은 모양이고, 키는 즉석에서 만든다.
 * 공개키를 테스트가 들고 있으므로 <b>서명이 진짜로 맞는지</b> 검증할 수 있다.
 */
final class FakeServiceAccount {

    static final String PROJECT_ID = "test-project";
    static final String CLIENT_EMAIL = "firebase-adminsdk-test@test-project.iam.gserviceaccount.com";
    static final String PRIVATE_KEY_ID = "test-key-id";

    private FakeServiceAccount() {
    }

    static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static Path write(Path dir, KeyPair keyPair, String tokenUri) {
        return write(dir, "service_account", keyPair, tokenUri);
    }

    static Path write(Path dir, String type, KeyPair keyPair, String tokenUri) {
        Map<String, String> json = new LinkedHashMap<>();
        json.put("type", type);
        json.put("project_id", PROJECT_ID);
        json.put("private_key_id", PRIVATE_KEY_ID);
        json.put("private_key", pem(keyPair));
        json.put("client_email", CLIENT_EMAIL);
        json.put("token_uri", tokenUri);
        Path file = dir.resolve("service-account-" + type + ".json");
        try {
            Files.writeString(file, new ObjectMapper().writeValueAsString(json));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return file;
    }

    /** 실제 키 파일처럼 64자마다 줄바꿈한 PKCS#8 PEM. */
    static String pem(KeyPair keyPair) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(keyPair.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + body + "\n-----END PRIVATE KEY-----\n";
    }
}
