package com.seoulection.configuration.kafka;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.listener.CommonContainerStoppingErrorHandler;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;

import static org.assertj.core.api.Assertions.assertThat;

class SeoulectionKafkaAutoConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SeoulectionKafkaAutoConfiguration.class));

    @Test
    void disabledUnlessExplicitlyEnabled() {
        runner.run(context -> assertThat(context).doesNotHaveBean(CommonErrorHandler.class));
    }

    @Test
    void stopsConsumptionWhenEnabled() {
        runner.withPropertyValues("seoulection.kafka.enabled=true").run(context ->
                assertThat(context.getBean(CommonErrorHandler.class))
                        .isInstanceOf(CommonContainerStoppingErrorHandler.class));
    }

    @Test
    void serviceErrorPolicyTakesPrecedence() {
        CommonErrorHandler custom = new DefaultErrorHandler();
        runner.withPropertyValues("seoulection.kafka.enabled=true")
                .withBean(CommonErrorHandler.class, () -> custom)
                .run(context -> assertThat(context.getBean(CommonErrorHandler.class)).isSameAs(custom));
    }
}
