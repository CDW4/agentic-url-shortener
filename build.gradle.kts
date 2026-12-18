plugins {
    java
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.example"
version = "1.0.0"

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

repositories { mavenCentral() }

// OneDrive locks files while it syncs them, and Gradle then cannot clean its build folder on
// Windows. If the project sits inside OneDrive, build in the home folder instead.
val oneDrive = listOf("OneDrive", "OneDriveConsumer", "OneDriveCommercial").mapNotNull { System.getenv(it) }
if (oneDrive.any { projectDir.absolutePath.startsWith(it, ignoreCase = true) }) {
    layout.buildDirectory.set(file(System.getProperty("user.home") + "/.agentic-sdlc/build"))
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Fast unit tests: the build tool is faked, so no Gradle-in-Gradle.
tasks.test {
    useJUnitPlatform { excludeTags("e2e") }
}

// End-to-end scenarios: the engine really generates, compiles and tests the
// Java URL shortener with Gradle. Slow (minutes); writes ~/.agentic-sdlc/runs for review.
tasks.register<Test>("e2eTest") {
    description = "Runs the greenfield, brownfield, ambiguous and rollback scenarios for real."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("e2e") }
    systemProperty("agentic.root", projectDir.absolutePath)
    testLogging { events("passed", "failed"); showStandardStreams = false }
}

tasks.withType<JavaCompile> { options.release.set(17) }
