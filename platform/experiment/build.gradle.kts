// A/B 실험 플래그 평가. 여러 서비스가 같은 실험 대상을 같은 방식으로 판정해야 한다.
plugins { `java-library` }
dependencies {
    compileOnly("org.springframework.boot:spring-boot-starter")
}
