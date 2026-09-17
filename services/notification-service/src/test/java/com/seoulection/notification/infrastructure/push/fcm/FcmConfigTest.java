package com.seoulection.notification.infrastructure.push.fcm;

import com.seoulection.notification.application.port.PushSender;
import com.seoulection.notification.infrastructure.push.LoggingPushSender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code app.notification.push-provider} 값에 따라 <b>어느 발송기가 뜨는가, 언제 기동이 실패하는가.</b>
 *
 * <p>🔴 핵심은 "조용히 안 보내는 상태"가 없다는 것이다 — 발송기를 못 만들면 떠 있지 말아야 한다.
 * {@link NeedsPushSender} 는 실제 앱에서 {@code NewProductNotifier} 가 하는 역할(발송기 주입)을 대신한다.
 */
class FcmConfigTest {

    private static final String UNREACHABLE_TOKEN_URI = "http://127.0.0.1:9/token";

    @TempDir
    Path tempDir;

    /**
     * ⚠️ 변환 서비스를 넣는 이유: {@code SpringApplication} 은 {@code ApplicationConversionService} 를 등록해
     * {@code "3s"} 를 {@code Duration} 으로 바꾸지만, 맨 {@code ApplicationContextRunner} 에는 없다.
     * 빼면 모든 fcm 케이스가 "String → Duration 변환 불가"라는 <b>엉뚱한 이유로</b> 기동 실패해, 실패 단언이 공짜로 통과한다.
     */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> context.getBeanFactory()
                    .setConversionService(ApplicationConversionService.getSharedInstance()))
            .withUserConfiguration(LoggingPushSender.class, FcmConfig.class, NeedsPushSender.class);

    @Test
    @DisplayName("값이 없으면 logging — 기존 동작 그대로")
    void defaultsToLogging() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).getBean(PushSender.class).isInstanceOf(LoggingPushSender.class);
        });
    }

    @Test
    @DisplayName("fcm + 올바른 키 파일 → FCM 발송기 하나만 뜬다(logging 과 공존하지 않는다)")
    void fcmWithCredentials() {
        Path file = FakeServiceAccount.write(tempDir, FakeServiceAccount.generateKeyPair(), UNREACHABLE_TOKEN_URI);

        runner.withPropertyValues(
                        "app.notification.push-provider=fcm",
                        "app.notification.fcm.credentials-path=" + file)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(PushSender.class);
                    assertThat(context).getBean(PushSender.class).isInstanceOf(FcmPushSender.class);
                });
    }

    @Test
    @DisplayName("🔴 fcm 인데 키 경로가 비었다 → 기동 실패")
    void fcmWithoutCredentialsPath() {
        runner.withPropertyValues("app.notification.push-provider=fcm")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootMessage(context.getStartupFailure())).contains("credentials-path");
                });
    }

    @Test
    @DisplayName("🔴 fcm 인데 키 파일이 없다 → 기동 실패")
    void fcmWithMissingFile() {
        runner.withPropertyValues(
                        "app.notification.push-provider=fcm",
                        "app.notification.fcm.credentials-path=" + tempDir.resolve("nope.json"))
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("🔴 서비스 계정 키가 아닌 Firebase 파일(google-services.json 등) → 기동 실패, 메시지에 키 내용이 없다")
    void wrongKindOfFile() {
        KeyPair keyPair = FakeServiceAccount.generateKeyPair();
        Path file = FakeServiceAccount.write(tempDir, "authorized_user", keyPair, UNREACHABLE_TOKEN_URI);

        runner.withPropertyValues(
                        "app.notification.push-provider=fcm",
                        "app.notification.fcm.credentials-path=" + file)
                .run(context -> {
                    assertThat(context).hasFailed();
                    String message = fullMessage(context.getStartupFailure());
                    assertThat(message).contains("service_account");
                    assertThat(message).doesNotContain("PRIVATE KEY");
                });
    }

    @Test
    @DisplayName("🔴 private_key 가 깨졌다 → 기동 실패, 메시지에 키 조각이 없다")
    void brokenPrivateKey() throws Exception {
        KeyPair keyPair = FakeServiceAccount.generateKeyPair();
        Path file = FakeServiceAccount.write(tempDir, keyPair, UNREACHABLE_TOKEN_URI);
        String pemBody = FakeServiceAccount.pem(keyPair).lines().skip(1).findFirst().orElseThrow();
        String broken = Files.readString(file).replace(pemBody, pemBody.substring(0, 20) + "!!!");
        Files.writeString(file, broken);

        runner.withPropertyValues(
                        "app.notification.push-provider=fcm",
                        "app.notification.fcm.credentials-path=" + file)
                .run(context -> {
                    assertThat(context).hasFailed();
                    String message = fullMessage(context.getStartupFailure());
                    assertThat(message).contains("private_key");
                    assertThat(message).doesNotContain(pemBody.substring(0, 20));
                });
    }

    @Test
    @DisplayName("🔴 값 오타(fcmm) → 발송기가 하나도 없어 기동 실패 — 조용히 안 보내는 상태로 뜨지 않는다")
    void typoFailsLoudly() {
        runner.withPropertyValues("app.notification.push-provider=fcmm")
                .run(context -> assertThat(context).hasFailed());
    }

    private static String rootMessage(Throwable failure) {
        Throwable t = failure;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return String.valueOf(t.getMessage());
    }

    /** 원인 사슬 전체의 메시지 — 키 조각이 어느 층에서든 새지 않았는지 본다. */
    private static String fullMessage(Throwable failure) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = failure; t != null; t = t.getCause()) {
            sb.append(t.getMessage()).append('\n');
        }
        return sb.toString();
    }

    @Configuration(proxyBeanMethods = false)
    static class NeedsPushSender {

        /** ⚠️ 받은 발송기를 그대로 돌려주면 이 빈도 {@code PushSender} 로 잡혀 "빈 2개"가 된다 — 감싼다. */
        @Bean
        PushSenderConsumer pushSenderConsumer(PushSender pushSender) {
            return new PushSenderConsumer(pushSender);
        }
    }

    record PushSenderConsumer(PushSender pushSender) {
    }
}
