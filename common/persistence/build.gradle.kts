// 영속 계층 공통 — 생성·수정 시각 자동 기록(BaseEntity).
//
// JPA 의존을 허용하는 인프라 모듈이며, 순수 도메인/core 모듈이 아니다.
// common:security 에 의존하지 않는다. 로그인 계정을 조회하는 AuditorAware 구현체는
// 실행 애플리케이션에서 빈으로 제공하고, 공통 모듈은 Spring Data 계약만 사용한다.
plugins { `java-library` }
dependencies {
    // compileOnly: JPA 타입에 기대어 컴파일될 뿐, 제공은 쓰는 서비스가 한다.
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
}
