package com.seoulection.notification.infrastructure.push.fcm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

/**
 * Firebase 콘솔에서 받은 <b>서비스 계정 키 파일</b>(JSON) 중 FCM 발송에 필요한 값.
 *
 * <p>🔴 <b>예외 메시지에 파일 내용을 싣지 않는다.</b> 파싱 실패를 친절하게 알리려고 원문을 붙이면
 * 개인키가 기동 로그로 그대로 나간다. 무엇이 틀렸는지(필드 이름)만 말한다.
 *
 * @param tokenUri OAuth 토큰 교환 주소. 파일에 적힌 값을 쓴다 — JWT 의 {@code aud} 도 이 값이어야 한다.
 */
record ServiceAccount(
        String projectId,
        String clientEmail,
        String privateKeyId,
        RSAPrivateKey privateKey,
        URI tokenUri
) {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 🔴 실패하면 기동이 멈춰야 한다 — 호출자(빈 설정)는 이 예외를 삼키지 말 것. */
    static ServiceAccount load(Path path) {
        String raw;
        try {
            raw = Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException("FCM 서비스 계정 키 파일을 읽을 수 없다: " + path, e);
        }

        KeyFile file;
        try {
            file = JSON.readValue(raw, KeyFile.class);
        } catch (JacksonException e) {
            // ⚠️ e 를 cause 로 넘기지 않는다 — Jackson 예외 메시지는 입력 일부를 인용할 수 있다.
            throw new IllegalStateException("FCM 서비스 계정 키 파일이 JSON 이 아니다: " + path);
        }
        return file.toServiceAccount(path);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record KeyFile(
            @JsonProperty("type") String type,
            @JsonProperty("project_id") String projectId,
            @JsonProperty("private_key_id") String privateKeyId,
            @JsonProperty("private_key") String privateKey,
            @JsonProperty("client_email") String clientEmail,
            @JsonProperty("token_uri") String tokenUri
    ) {
        ServiceAccount toServiceAccount(Path path) {
            // 웹 API 키·google-services.json 같은 "다른 Firebase 파일"을 잘못 넣는 실수가 흔하다.
            if (!"service_account".equals(type)) {
                throw new IllegalStateException(
                        "FCM 자격증명은 서비스 계정 키여야 한다(type=service_account): " + path);
            }
            return new ServiceAccount(
                    require(projectId, "project_id", path),
                    require(clientEmail, "client_email", path),
                    privateKeyId, // 선택 — JWT 헤더의 kid 로만 쓴다
                    parsePrivateKey(require(privateKey, "private_key", path), path),
                    URI.create(require(tokenUri, "token_uri", path)));
        }

        private static String require(String value, String field, Path path) {
            if (value == null || value.isBlank()) {
                throw new IllegalStateException("FCM 서비스 계정 키 파일에 " + field + " 가 없다: " + path);
            }
            return value;
        }

        /** PEM(PKCS#8) → RSA 개인키. 머리·꼬리줄과 줄바꿈을 벗기고 Base64 를 푼다. */
        private static RSAPrivateKey parsePrivateKey(String pem, Path path) {
            String base64 = pem
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            try {
                byte[] der = Base64.getDecoder().decode(base64);
                return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                        .generatePrivate(new PKCS8EncodedKeySpec(der));
            } catch (IllegalArgumentException | GeneralSecurityException | ClassCastException e) {
                throw new IllegalStateException("FCM 서비스 계정 키 파일의 private_key 를 RSA 키로 읽을 수 없다: " + path);
            }
        }
    }
}
