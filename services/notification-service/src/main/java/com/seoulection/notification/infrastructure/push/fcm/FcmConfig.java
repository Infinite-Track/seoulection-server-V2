package com.seoulection.notification.infrastructure.push.fcm;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;

/**
 * {@code app.notification.push-provider=fcm} 일 때 FCM 발송기를 만든다.
 *
 * <p>{@code LoggingPushSender} 는 {@code havingValue="logging"} 이라 둘이 동시에 뜨지 않는다.
 * 값을 틀리게 적으면({@code fcmm}) {@code PushSender} 빈이 하나도 없어 <b>기동이 실패한다</b> — 조용히 안 보내는 것보다 낫다.
 *
 * <p>🔴 자격증명 경로가 비었거나 파일이 틀리면 <b>기동을 실패시킨다.</b> 발송기를 만들지 못한 채 떠 있으면
 * 알림 목록에는 쌓이는데 푸시는 아무에게도 안 가 "되는 것처럼" 보인다.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.notification.push-provider", havingValue = "fcm")
class FcmConfig {

    @Bean
    FcmPushSender fcmPushSender(
            @Value("${app.notification.fcm.credentials-path:}") String credentialsPath,
            @Value("${app.notification.fcm.api-base-url:https://fcm.googleapis.com}") String apiBaseUrl,
            @Value("${app.notification.fcm.connect-timeout:3s}") Duration connectTimeout,
            @Value("${app.notification.fcm.read-timeout:5s}") Duration readTimeout) {
        if (credentialsPath.isBlank()) {
            throw new IllegalStateException(
                    "push-provider=fcm 인데 app.notification.fcm.credentials-path(FIREBASE_CREDENTIALS_PATH)가 비어 있다");
        }
        return assemble(ServiceAccount.load(Path.of(credentialsPath)), apiBaseUrl,
                connectTimeout, readTimeout, Clock.systemUTC());
    }

    /**
     * 발송기 조립. 🔴 계약 테스트도 <b>이 메서드로</b> 만든다 — 테스트가 HTTP 클라이언트를 따로 고르면
     * 아래 401 함정 같은 운영 전용 버그를 못 잡는다.
     *
     * <p>🔴 {@code SimpleClientHttpRequestFactory}({@code HttpURLConnection}) 로 바꾸지 말 것 — 본문을 실은 요청이
     * <b>401 을 받으면 응답 본문을 버린다</b>(2026-09-15 실측: 401 → 빈 본문, 404 → 정상). 그러면 FCM 의
     * {@code THIRD_PARTY_AUTH_ERROR}(APNs 설정 오류)를 못 읽어 "우리 토큰 만료"로 오판하고 재시도한다.
     * {@code JdkClientHttpRequestFactory} 는 401 본문을 그대로 준다.
     *
     * <p>⚠️ 타임아웃을 빼지 말 것 — 발송은 스케줄러 스레드에서 기기마다 순차로 돈다.
     * FCM 이 응답하지 않으면 스캔 전체가 그만큼 멈춘다.
     * ⚠️ RestClient.Builder 를 주입받지 말 것 — Boot 4 에서 그 빈이 항상 있지는 않다(RestNewProductFeed 참조).
     */
    static FcmPushSender assemble(ServiceAccount account, String apiBaseUrl,
                                  Duration connectTimeout, Duration readTimeout, Clock clock) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(readTimeout);
        RestClient restClient = RestClient.builder().requestFactory(factory).build();

        var tokens = new GoogleAccessTokenProvider(account, restClient, clock);
        return new FcmPushSender(restClient, tokens, apiBaseUrl, account.projectId());
    }
}
