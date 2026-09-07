// 범용 플래그 평가만 제공한다. 실험별 variant와 실패 정책은 서비스가 소유한다.
plugins { `java-library` }
dependencies {
    implementation("com.posthog:posthog-server:2.10.0")
    implementation("org.slf4j:slf4j-api")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}
