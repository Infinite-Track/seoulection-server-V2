package com.seoulection.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 문서 정의(springdoc). Postman·Swagger UI가 이 스펙을 읽어 요청을 만든다.
 *
 * <p><b>왜 인증 스킴을 명시하나:</b> 이 API는 {@code /auth/*}와 일부 조회를 뺀 <b>거의 전부가 보호</b>다
 * ({@code SecurityConfig}의 기본값이 authenticated). 스킴을 안 적으면 생성된 스펙에 인증 정보가 빠져,
 * Postman으로 import한 요청이 전부 401이 나면서 원인이 스펙에 드러나지 않는다.
 *
 * <p>⚠️ 이 클래스가 쓰는 {@code io.swagger.v3.oas.models.*}는 springdoc이 딸려오는 <b>Jackson 2</b> 계열
 * 라이브러리다. 앱의 직렬화는 여전히 <b>Jackson 3</b>({@code tools.jackson.databind})이니 섞지 말 것 —
 * 자세한 내용은 {@code .claude/rules/likely-mistakes.md} 참조.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    OpenAPI seoulectionOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("MySeoulection API")
                        .version("v1")
                        .description("""
                                셀카 기반 피부 분석 · K-뷰티 개인화 큐레이션 API.

                                인증: POST /api/v1/auth/login 의 accessToken 을 Authorization: Bearer 로 보낸다.
                                응답 봉투가 두 가지다 — 대부분 {success, data, error} 이지만
                                일부(로그인·설문·피부분석)는 ApiResponse.bare() 라 봉투 없이 바로 내려온다.
                                """))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("POST /api/v1/auth/login 응답의 accessToken (봉투 없음 — 최상위 필드)")))
                // 기본값을 "인증 필요"로 둔다. SecurityConfig가 그렇기 때문 — 스펙이 코드와 같은 기본값을 갖게 한다.
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
