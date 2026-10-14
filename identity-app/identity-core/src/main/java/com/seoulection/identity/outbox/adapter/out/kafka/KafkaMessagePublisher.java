package com.seoulection.identity.outbox.adapter.out.kafka;

import com.seoulection.identity.outbox.application.port.out.MessagePublisher;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * outbox 의 JSON 문자열을 <b>그대로</b> 보낸다.
 *
 * <h2>왜 Boot 의 KafkaTemplate 을 그대로 안 쓰나</h2>
 * 공통 설정(configuration:kafka)의 value 직렬화는 {@code JacksonJsonSerializer} 다. 이미 JSON 인 문자열을 넘기면
 * <b>한 번 더 감싸</b> {@code "\"{...}\""} 가 되고, 헤더에 Java 클래스 이름({@code __TypeId__})까지 붙는다 —
 * Python 소비자가 못 읽는 계약이 된다(계약 저장소 README). 그래서 Boot 가 만든 ProducerFactory 를 받아
 * <b>직렬화만 문자열로 바꾼 사본</b>으로 템플릿을 만든다. 접속 정보·{@code acks=all}·멱등성은 공통 설정 그대로다.
 *
 * <p>⚠️ 사본 템플릿을 빈으로 노출하지 않는다 — {@code KafkaTemplate} 빈을 정의하면 Boot 의 기본 템플릿이 물러난다.
 *
 * <h2>타임아웃을 짧게 잡는 이유</h2>
 * 릴레이는 outbox 행을 잠근 채 이 메서드를 기다린다. 기본값(메타데이터 대기 60초·전달 120초)이면 브로커 장애 때
 * 잠금이 그만큼 길어진다. 실패해도 다음 회차에 다시 보내므로 빨리 포기하는 편이 낫다.
 */
@Component
public class KafkaMessagePublisher implements MessagePublisher, DisposableBean {

    private final KafkaTemplate<Object, Object> template;
    private final Duration sendTimeout;

    public KafkaMessagePublisher(ProducerFactory<Object, Object> producerFactory,
                                 @Value("${identity.outbox.send-timeout:10s}") Duration sendTimeout) {
        long timeoutMs = sendTimeout.toMillis();
        this.template = new KafkaTemplate<>(producerFactory, Map.of(
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.MAX_BLOCK_MS_CONFIG, timeoutMs / 2,
                ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, (int) (timeoutMs / 2),
                // 멱등 프로듀서는 delivery.timeout >= linger + request.timeout 이어야 기동한다.
                ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, (int) timeoutMs));
        this.sendTimeout = sendTimeout;
    }

    @Override
    public void publish(String topic, String key, String payload) {
        try {
            template.send(topic, key, payload).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Kafka 발행 대기 중 인터럽트: topic=" + topic, e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Kafka 발행 실패: topic=" + topic + " key=" + key, e);
        }
    }

    @Override
    public void destroy() {
        template.destroy();
    }
}
