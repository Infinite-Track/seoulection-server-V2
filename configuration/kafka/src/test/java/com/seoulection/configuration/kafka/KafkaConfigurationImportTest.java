package com.seoulection.configuration.kafka;

import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonContainerStoppingErrorHandler;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaConfigurationImportTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Application.class)
            .withPropertyValues("spring.config.import=classpath:seoulection-kafka.yml",
                    "KAFKA_BOOTSTRAP_SERVERS=localhost:19092");

    @Test
    void importsDefaultsAndDiscoversAutoConfigurationWithoutComponentScan() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(KafkaTemplate.class);
            assertThat(context.getBean(CommonErrorHandler.class))
                    .isInstanceOf(CommonContainerStoppingErrorHandler.class);
            var producer = context.getBean(DefaultKafkaProducerFactory.class).getConfigurationProperties();
            assertThat(producer).containsEntry("acks", "all").containsEntry("enable.idempotence", "true");
            var consumer = context.getBean(DefaultKafkaConsumerFactory.class).getConfigurationProperties();
            assertThat(consumer).containsEntry("enable.auto.commit", false)
                    .containsEntry("auto.offset.reset", "earliest");
            // 계약 이벤트용 팩토리가 하나 더 있으므로 타입이 아니라 이름으로 꺼낸다.
            var factory = context.getBean("kafkaListenerContainerFactory", ConcurrentKafkaListenerContainerFactory.class);
            assertThat(factory.getContainerProperties().getAckMode()).isEqualTo(ContainerProperties.AckMode.RECORD);
        });
    }

    @Test
    @DisplayName("계약 이벤트 팩토리는 값을 문자열로 받고(타입 헤더 불필요) 실패를 건너뛰지 않고 재시도한다")
    void contractEventFactoryReadsPlainJsonAndRetriesForever() {
        runner.run(context -> {
            var factory = context.getBean(ContractEventListenerAutoConfiguration.CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY,
                    ConcurrentKafkaListenerContainerFactory.class);
            var consumer = factory.getConsumerFactory().getConfigurationProperties();
            assertThat(consumer)
                    .containsEntry("key.deserializer", StringDeserializer.class)
                    .containsEntry("value.deserializer", StringDeserializer.class)
                    .containsEntry("enable.auto.commit", false)
                    .doesNotContainKey("spring.json.use.type.headers");
            assertThat(factory.getContainerProperties().getAckMode()).isEqualTo(ContainerProperties.AckMode.RECORD);
            assertThat(ReflectionTestUtils.getField(factory, "commonErrorHandler")).isInstanceOf(DefaultErrorHandler.class);
            assertThat(factory.getContainerProperties().isMissingTopicsFatal())
                    .as("토픽이 없어도 서비스가 떠야 한다 — 탈퇴 정리 때문에 핵심 기능이 멈추면 안 된다").isFalse();

            // 기본 팩토리는 그대로 "멈춤" 정책이다 — 계약 팩토리의 재시도 정책이 새지 않는다.
            var defaultFactory = context.getBean("kafkaListenerContainerFactory", ConcurrentKafkaListenerContainerFactory.class);
            assertThat(ReflectionTestUtils.getField(defaultFactory, "commonErrorHandler"))
                    .isInstanceOf(CommonContainerStoppingErrorHandler.class);
            assertThat(defaultFactory.getContainerProperties().isMissingTopicsFatal()).isTrue();
        });
    }

    @Test
    void deploymentPropertiesOverrideImportedDefaults() {
        runner.withPropertyValues("spring.kafka.consumer.auto-offset-reset=latest")
                .run(context -> assertThat(context.getBean(DefaultKafkaConsumerFactory.class)
                        .getConfigurationProperties()).containsEntry("auto.offset.reset", "latest"));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class Application { }
}
