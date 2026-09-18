package com.seoulection.configuration.kafka;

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
            var factory = context.getBean(ConcurrentKafkaListenerContainerFactory.class);
            assertThat(factory.getContainerProperties().getAckMode()).isEqualTo(ContainerProperties.AckMode.RECORD);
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
