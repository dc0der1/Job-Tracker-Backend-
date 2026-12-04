plugins {
	java
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
	// GraalVM native image: `./gradlew nativeCompile` (see Dockerfile). Same version Spring Boot 4.2 is built against.
	id("org.graalvm.buildtools.native") version "1.1.18"
	// Bytecode enhancement at build time, so entities can load lazily without the
	// proxy classes Hibernate would otherwise generate at runtime (impossible in a
	// native image). Same version as the Hibernate that Spring Boot 4.2 brings.
	id("org.hibernate.orm") version "7.4.15.Final"
}

group = "com.example"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		// 25 is the LTS release GraalVM native-image supports.
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-restclient")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-web:4.2.0")
	implementation("org.postgresql:postgresql:42.7.15")
	implementation("io.jsonwebtoken:jjwt:0.13.0")
	implementation("io.jsonwebtoken:jjwt-api:0.13.0")
	implementation("io.jsonwebtoken:jjwt-impl:0.13.0")
	implementation("io.jsonwebtoken:jjwt-jackson:0.13.0")
	// Cloudflare R2 (S3-compatible) for uploaded documents. The JDK-based HTTP
	// client keeps the native image small; the default clients are left out.
	implementation(platform("software.amazon.awssdk:bom:2.46.7"))
	implementation("software.amazon.awssdk:s3") {
		exclude(group = "software.amazon.awssdk", module = "apache-client")
		exclude(group = "software.amazon.awssdk", module = "apache5-client")
		exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
	}
	implementation("software.amazon.awssdk:url-connection-client")
	compileOnly("org.projectlombok:lombok")
	annotationProcessor("org.projectlombok:lombok")
	testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
	testImplementation("org.springframework.boot:spring-boot-starter-restclient-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-client-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-test:4.2.0")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test:4.2.0")
	testImplementation("org.junit.jupiter:junit-jupiter-api:6.2.0-M1")
	testImplementation("org.mockito:mockito-core:5.24.0")
	testImplementation("com.h2database:h2:2.5.252")
	testImplementation("org.assertj:assertj-core:4.0.0-M1")
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testCompileOnly("org.projectlombok:lombok")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
	testAnnotationProcessor("org.projectlombok:lombok")
}

hibernate {
	enhancement {}
}

tasks.withType<Test> {
	useJUnitPlatform()
	// Like production (Cloud Run runs in UTC). The tests' H2 database otherwise
	// shifts "timestamp with time zone" values by the machine's UTC offset.
	systemProperty("user.timezone", "UTC")
}
