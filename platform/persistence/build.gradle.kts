// 영속 계층 공통 — 생성·수정 시각 자동 기록(BaseEntity).
//
// 🔴 **platform:security 에 의존하지 않는다. 앞으로도 하지 말 것.**
//    "누가" 컬럼을 두지 않기로 했으므로(명세 A-18) SecurityContext 를 볼 일이 없고,
//    Security 가 클래스패스에 **없다는 사실이 그 규칙을 컴파일로 강제**한다.
plugins { `java-library` }
dependencies {
    // compileOnly: JPA 타입에 기대어 컴파일될 뿐, 제공은 쓰는 서비스가 한다.
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
}
