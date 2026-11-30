plugins {
    java
    application
}

group = "ua.kpi.comsys"
version = "1.0.0"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

application {
    mainClass = "ua.kpi.comsys.vthreads.PerformanceBenchmarkMain"
    // Параметри бенчмарку можна передати через -Pargs="..." або змінити тут.
    applicationDefaultJvmArgs = listOf("-Xms512m", "-Xmx2g")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:all")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = false
    }
}

// ./gradlew run --args="--requests=10000 --pool=200"
tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}
