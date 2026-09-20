package com.seoulection;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 제품 어드민 서비스 — 검수 중인 상품(MongoDB)과 판매 링크·성분·특성 정의(PostgreSQL)의 <b>쓰기 쪽</b>.
 *
 * <p>사용자 트래픽을 받지 않는다. {@code /internal/admin/v1/**} 만 열고, 호출자는 seoulection-admin(백오피스)이다.
 * 게이트웨이는 {@code /internal} 을 라우팅하지 않는다.
 *
 * <p>⚠️ 패키지가 {@code com.seoulection} 인 이유: 공통 인증({@code com.seoulection.configuration.security})이
 * 아직 컴포넌트 스캔으로 붙는다. 이 클래스를 {@code com.seoulection.product.admin} 아래로 내리면 스캔에서 빠져
 * <b>인증이 통째로 안 걸린 채 기동</b>한다. 인증이 자동 설정으로 바뀌면 그때 내린다.
 */
@SpringBootApplication
public class ProductAdminApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProductAdminApplication.class, args);
    }
}
