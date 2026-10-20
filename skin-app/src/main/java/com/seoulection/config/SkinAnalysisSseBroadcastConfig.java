package com.seoulection.config;

import com.seoulection.skin.adapter.in.event.SkinAnalysisSseBroadcast;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/** 모든 skin 포드가 분석 완료 방송 채널을 듣게 한다 — {@link SkinAnalysisSseBroadcast} 참조. */
@Configuration(proxyBeanMethods = false)
public class SkinAnalysisSseBroadcastConfig {

    @Bean
    RedisMessageListenerContainer skinAnalysisSseBroadcastListener(RedisConnectionFactory connectionFactory,
                                                                   SkinAnalysisSseBroadcast broadcast) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(broadcast, new ChannelTopic(SkinAnalysisSseBroadcast.CHANNEL));
        return container;
    }
}
