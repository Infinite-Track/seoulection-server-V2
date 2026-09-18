// Kafka를 사용하는 실행 서비스에서만 명시적으로 의존한다.
plugins { `java-library` }

dependencies {
    api("org.springframework.boot:spring-boot-starter-kafka")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}
