plugins { `java-library` }

dependencies {
    api(project(":services:product-service:product-catalog"))
    compileOnly("org.springframework:spring-context")
    compileOnly("org.springframework.boot:spring-boot-autoconfigure")
}
