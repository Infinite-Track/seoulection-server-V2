package com.seoulection.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

@Configuration
public class S3Config {

    @Bean
    S3Client skinImageS3Client(@Value("${skin.images.region}") String region,
                               @Value("${skin.images.endpoint:}") String endpoint) {
        var builder = S3Client.builder().region(Region.of(region));
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint)).forcePathStyle(true);
        }
        return builder.build();
    }

    /** 브라우저가 얼굴 사진을 skin-app을 거치지 않고 S3에 직접 올릴 때 사용할 짧은 수명의 PUT URL을 서명한다. */
    @Bean
    S3Presigner skinImageS3Presigner(@Value("${skin.images.region}") String region,
                                     @Value("${skin.images.endpoint:}") String endpoint) {
        var builder = S3Presigner.builder().region(Region.of(region));
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        }
        return builder.build();
    }
}
