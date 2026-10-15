package com.seoulection.configuration.kafka;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

import java.util.HashMap;
import java.util.Map;

/**
 * 계약 이벤트(seoulection-event-contracts)를 받는 리스너용 팩토리 —
 * {@code @KafkaListener(containerFactory = CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY)}.
 *
 * <p>계약 이벤트는 <b>타입 헤더 없는 순수 JSON</b>이다(소비자에 Python 이 있다 — 계약 저장소 README).
 * 공통 기본값({@code JacksonJsonDeserializer} + {@code spring.json.use.type.headers=true})으로는 못 읽으므로
 * 값을 문자열로 받는 팩토리를 따로 둔다. 리스너가 본문의 {@code eventType}·{@code schemaVersion} 으로 판단한다.
 *
 * <p>⚠️ 서비스의 {@code application.properties} 에서 {@code spring.kafka.consumer.value-deserializer} 를 바꾸는 것으로는
 * 안 된다 — import 한 {@code seoulection-kafka.yml} 이 이겨서 조용히 무시된다(README "주의").
 *
 * <h2>실패하면 무제한 재시도</h2>
 * 계약 이벤트(예: 회원 탈퇴)는 <b>건너뛰면 안 된다</b> — 건너뛴 탈퇴는 개인정보가 영영 남는다. 그래서
 * 간격을 1초에서 최대 1분까지 늘려 가며 끝없이 다시 시도한다. DB 가 잠깐 죽으면 사람 손 없이 복구되고,
 * 깨진 메시지면 그 파티션이 거기서 멈춘다(consumer lag 알림으로 발견한다). 기본 팩토리의 "멈춤" 정책
 * ({@link SeoulectionKafkaAutoConfiguration})과 달리 일시 장애에 재시작이 필요 없다.
 *
 * <h2>토픽·브로커가 없어도 서비스는 뜬다</h2>
 * 공통 yml 의 {@code missing-topics-fatal=true} 를 이 팩토리에서만 끈다. 탈퇴 정리는 부가 기능인데, 켜 두면
 * 토픽이 아직 없거나 Kafka 가 잠깐 죽은 사이에 재시작한 서비스가 <b>통째로 안 뜬다</b>(skin 이면 피부 분석까지 멈춘다).
 * 꺼 두면 서비스는 뜨고 리스너만 연결·구독을 계속 시도하다가 토픽이 생기면 잡는다(메타데이터 갱신 때라 지연이 있을 수 있다).
 * 대가: 토픽 이름이 틀려도 기동이 막히지 않는다 → 소비가 0 인 것을 lag·로그로 봐야 한다.
 *
 * <p>Boot 의 Kafka 자동 설정 <b>뒤에</b> 돈다 — 그쪽이 만든 ConsumerFactory·설정기를 재사용한다.
 * 그게 없으면(Kafka 자동 설정이 꺼진 컨텍스트) 이 팩토리도 안 만든다. 이 팩토리를 지정한 리스너가 있으면
 * "No bean named ..." 로 기동이 실패하므로 조용히 묻히지 않는다.
 */
@AutoConfiguration(afterName = "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration")
@ConditionalOnProperty(prefix = "seoulection.kafka", name = "enabled", havingValue = "true")
@ConditionalOnBean(ConcurrentKafkaListenerContainerFactoryConfigurer.class)
public class ContractEventListenerAutoConfiguration {

    public static final String CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY = "contractEventKafkaListenerContainerFactory";

    private static final long RETRY_INITIAL_INTERVAL_MS = 1_000;
    private static final double RETRY_MULTIPLIER = 2.0;
    private static final long RETRY_MAX_INTERVAL_MS = 60_000;

    @Bean(CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY)
    ConcurrentKafkaListenerContainerFactory<Object, Object> contractEventKafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer, ConsumerFactory<?, ?> consumerFactory) {
        ConcurrentKafkaListenerContainerFactory<Object, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();
        // 그룹·ack-mode·missing-topics-fatal 등 spring.kafka.listener.* 는 Boot 설정 그대로 받는다.
        configurer.configure(factory, new DefaultKafkaConsumerFactory<>(stringConsumerConfig(consumerFactory)));
        // configure 가 넣은 공통 yml 의 missing-topics-fatal=true 를 덮는다(위 "토픽·브로커가 없어도" 참조).
        factory.getContainerProperties().setMissingTopicsFatal(false);
        // configure 가 컨텍스트의 CommonErrorHandler(멈춤)를 넣으므로 그 뒤에 덮는다.
        factory.setCommonErrorHandler(retryForeverErrorHandler());
        return factory;
    }

    private static Map<String, Object> stringConsumerConfig(ConsumerFactory<?, ?> consumerFactory) {
        Map<String, Object> config = new HashMap<>(consumerFactory.getConfigurationProperties());
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        // JacksonJsonDeserializer 전용 키 — 남겨 두면 "알 수 없는 설정" 경고만 찍힌다.
        config.keySet().removeIf(key -> key.startsWith("spring.json."));
        return config;
    }

    /**
     * 🔴 {@link DefaultErrorHandler} 는 기본적으로 일부 예외({@code ClassCastException}·변환 예외 등)를
     * "재시도 불가"로 보고 <b>로그만 남기고 건너뛴다.</b> 분류를 비워 모든 예외를 재시도 대상으로 만든다.
     */
    private static DefaultErrorHandler retryForeverErrorHandler() {
        ExponentialBackOff backOff = new ExponentialBackOff(RETRY_INITIAL_INTERVAL_MS, RETRY_MULTIPLIER);
        backOff.setMaxInterval(RETRY_MAX_INTERVAL_MS);
        backOff.setMaxElapsedTime(Long.MAX_VALUE);
        backOff.setMaxAttempts(Long.MAX_VALUE);
        DefaultErrorHandler handler = new DefaultErrorHandler(backOff);
        handler.setClassifications(Map.of(), true);
        return handler;
    }
}
