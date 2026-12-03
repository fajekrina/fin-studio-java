plugins {
    java
    jacoco
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

group = "id.co.bni"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    // Ganti/tambahkan mirror repository sendiri jika Maven Central tidak bisa diakses langsung.
    mavenCentral()
}

dependencies {
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.opentelemetry)
    implementation(libs.flyway.database.oracle)
    // PostgreSQL masih didukung sebagai database kedua (docs/database.md).
    implementation(libs.flyway.database.postgresql)
    implementation(libs.spring.security.crypto)
    implementation(libs.ulid.creator)
    implementation(libs.jinjava)

    runtimeOnly(libs.ojdbc11)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.boot.starter.data.jpa.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.wiremock)
    testImplementation(libs.archunit)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    // Nama parameter dibutuhkan untuk @RequestParam/@PathVariable tanpa nama eksplisit.
    options.compilerArgs.add("-parameters")
}

tasks.withType<Test>().configureEach {
    systemProperty("user.timezone", "UTC")
    jvmArgs("-Duser.timezone=UTC")
}

// Lokal & CI: unit + slice + API di atas Oracle (profil test, TEST_DB_*; docs/testing.md).
// Test bertag "postgres" butuh PostgreSQL (postgresTest); "parity" butuh service berjalan + fixture (parityTest).
tasks.test {
    useJUnitPlatform {
        excludeTags("postgres", "parity")
    }
    finalizedBy(tasks.jacocoTestReport)
}

val parityTest by tasks.registering(Test::class) {
    description = "Replay parity-fixtures ke service Java: -Dparity.baseUrl=... [-Dparity.fixtures=dir]"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("parity")
    }
    systemProperty("parity.baseUrl", System.getProperty("parity.baseUrl") ?: "")
    systemProperty("parity.fixtures", System.getProperty("parity.fixtures") ?: file("parity-fixtures").path)
    outputs.upToDateWhen { false }
}

val postgresTest by tasks.registering(Test::class) {
    description = "Test yang butuh PostgreSQL asli (CI: service postgres, env DB_URL/DB_USERNAME/DB_PASSWORD)."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("postgres")
    }
    shouldRunAfter(tasks.test)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
}

// Gate coverage: line coverage >= 80% untuk paket application dan common.
tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            element = "PACKAGE"
            includes = listOf("id.co.bni.finstudio.common.*", "id.co.bni.finstudio.*.application")
            limit {
                counter = "LINE"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

tasks.bootJar {
    archiveFileName = "fin-studio-service.jar"
}

tasks.jar {
    enabled = false
}

// Alat salin data PostgreSQL -> Oracle (tools/oracle-migrate). Source set terpisah: tidak ikut bootJar.
// .\gradlew.bat oracleMigrate --args="audit|copy [--truncate]|verify|rules-sql"
val oracleMigrateTool: SourceSet = sourceSets.create("oracleMigrate") {
    java.srcDir("tools/oracle-migrate/src/main/java")
}

dependencies {
    "oracleMigrateImplementation"(libs.jackson.databind)
    "oracleMigrateRuntimeOnly"(libs.ojdbc11)
    "oracleMigrateRuntimeOnly"(libs.postgresql)
    testImplementation(oracleMigrateTool.output)
}

tasks.register<JavaExec>("oracleMigrate") {
    description = "Salin/verifikasi data PostgreSQL -> Oracle. Koneksi dari env var atau .env (SRC_DB_*, TGT_DB_*)."
    group = "application"
    classpath = oracleMigrateTool.runtimeClasspath
    mainClass = "id.co.bni.finstudio.tools.oraclemigrate.OracleMigrate"
    workingDir = projectDir
}
