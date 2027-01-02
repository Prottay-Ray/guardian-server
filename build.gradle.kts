import net.ltgt.gradle.errorprone.errorprone

buildscript {
    dependencies {
        constraints {
            // The version that the Spring Boot plugin brings along has a known vulnerability.
            classpath("org.apache.commons:commons-lang3:3.21.0")
        }
    }
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }
}

plugins {
    checkstyle
    jacoco
    java
    pmd
    id("org.springframework.boot") version "4.2.1"
    id("io.spring.dependency-management") version "1.1.7"
    id("com.diffplug.spotless") version "8.12.0"
    id("net.ltgt.errorprone") version "5.2.0"
}

group = "io.github.prottay-ray"

// The OpenAPI document names the version. The time is left out, because it would make every build different.
springBoot {
    buildInfo {
        excludes.add("time")
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

repositories {
    mavenCentral()
}

// The lock files let OSV-Scanner see every library, including those that others bring along.
dependencyLocking {
    lockAllConfigurations()
}

val nullChecker by configurations.creating {
    extendsFrom(configurations.annotationProcessor.get())
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")
    implementation("org.springframework.boot:spring-boot-starter-session-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    // Not the starter, which would add endpoints that Guardian does not have.
    implementation("org.springframework.security:spring-security-oauth2-authorization-server")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.1")
    implementation("org.thymeleaf:thymeleaf")
    implementation("dev.cel:cel:0.16.0")
    implementation("io.modelcontextprotocol.sdk:mcp:2.2.1")
    implementation("io.micrometer:micrometer-registry-prometheus")
    runtimeOnly("org.bouncycastle:bcprov-jdk18on:1.87")
    runtimeOnly("org.postgresql:postgresql")

    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    nullChecker("com.google.errorprone:error_prone_core:2.54.0")
    nullChecker("com.uber.nullaway:nullaway:0.14.4")

    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-redis-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("com.icegreen:greenmail:2.1.18")
    testImplementation("io.netty:netty-pkitesting") {
        // Only for kinds of keys that the tests do not use.
        exclude(group = "org.bouncycastle")
    }
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    constraints {
        // The versions that Checkstyle brings along have known vulnerabilities.
        checkstyle("com.google.guava:guava:33.7.2-jre")
        checkstyle("org.codehaus.plexus:plexus-utils:3.6.1")
    }
}

spotless {
    java {
        target("src/*/java/**/*.java")
        palantirJavaFormat("2.103.0")
        removeUnusedImports()
        formatAnnotations()
    }
    kotlinGradle {
        ktlint()
    }
    format("misc") {
        target(
            "*.md",
            ".gitignore",
            ".gitattributes",
            ".editorconfig",
            "*.yaml",
            ".github/**/*.yml",
            "docs/**/*.md",
            "Dockerfile",
            ".dockerignore",
            "src/**/*.yaml",
            "src/**/*.sql",
            "config/**/*.xml",
        )
        trimTrailingWhitespace()
        endWithNewline()
    }
}

checkstyle {
    // Later releases need Java 21.
    toolVersion = "12.3.1"
    maxWarnings = 0
}

pmd {
    toolVersion = "7.30.0"
    isConsoleOutput = true
    ruleSets = emptyList()
    ruleSetFiles = files("config/pmd/ruleset.xml")
    sourceSets = listOf(project.sourceSets.main.get())
}

tasks.withType<JavaCompile>().configureEach {
    // Lombok claims only its own annotations, which the "processing" lint reports for every other one.
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-processing", "-Werror"))
}

tasks.compileJava {
    options.errorprone.enabled = false
}

tasks.compileTestJava {
    options.errorprone.enabled = false
}

/*
 * Compiles the code a second time, only to check it. The checker needs a newer Java than the one that Guardian is built
 * with, and this way only the checks need it.
 */
val checkNullness by tasks.registering(JavaCompile::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Checks that only what is marked as nullable can be null."
    source(sourceSets.main.get().java)
    classpath = sourceSets.main.get().compileClasspath
    destinationDirectory = temporaryDir
    javaCompiler = javaToolchains.compilerFor { languageVersion = JavaLanguageVersion.of(25) }
    options.release = 17
    options.annotationProcessorPath = nullChecker
    options.compilerArgs = listOf("-Xlint:none")
    options.errorprone {
        enabled = true
        disableAllChecks = true
        error("NullAway", "RequireExplicitNullMarking")
        option("NullAway:OnlyNullMarked", true)
        option("NullAway:JSpecifyMode", true)
        // JPA sets the fields of an entity after its constructor. EntityNullnessTest compares them with the tables.
        option(
            "NullAway:ExternalInitAnnotations",
            "jakarta.persistence.Entity,jakarta.persistence.Embeddable,jakarta.persistence.MappedSuperclass",
        )
        option(
            "NullAway:ExcludedFieldAnnotations",
            "jakarta.persistence.Id,org.springframework.data.annotation.CreatedDate,org.springframework.data.annotation.LastModifiedDate",
        )
    }
}

tasks.check {
    dependsOn(checkNullness)
}

/*
 * CI runs the tests in parts at the same time, with -PtestPart=1/3 and so on. Each of these lists is a part, and the last
 * part has every test that no list matches. So a new test always runs, whatever its name is.
 */
val testParts =
    listOf(
        listOf(
            "*.integration.*MigrationTest",
            "*.integration.OutageTest",
            "*.integration.SeveralInstancesTest",
            "*.integration.Sso*Test",
        ),
        listOf(
            "*.integration.Agent*Test",
            "*.integration.PasswordEmailTest",
            "*.integration.RolloutTest",
            "*.integration.Service*Test",
            "*.integration.Version*Test",
        ),
    )

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    providers.gradleProperty("testPart").orNull?.let { chosen ->
        val total = testParts.size + 1
        val part = (1..total).find { chosen == "$it/$total" }
        requireNotNull(part) { "There are $total parts of the tests, so testPart cannot be $chosen" }
        testParts.take(part - 1).flatten().forEach { filter.excludeTestsMatching(it) }
        testParts.getOrNull(part - 1)?.forEach { filter.includeTestsMatching(it) }
    }
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 3).coerceIn(1, 3)
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.SHORT
    }
}

jacoco {
    toolVersion = "0.8.16"
}

tasks.jacocoTestReport {
    mustRunAfter(tasks.test)
    // CI collects a file from each part of the tests.
    executionData.setFrom(layout.buildDirectory.asFileTree.matching { include("jacoco/**/*.exec") })
    reports.csv.required = true
}

// Only the executable archive is used, for example by the container image.
tasks.jar {
    enabled = false
}
