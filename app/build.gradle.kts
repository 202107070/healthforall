import java.util.UUID
import org.gradle.api.tasks.testing.Test

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Windows JVM argument files and OneDrive placeholders can make build outputs unreadable.
if (File.separatorChar == '\\' && rootDir.absolutePath.any { it.code > 127 }) {
    val checkoutId = UUID.nameUUIDFromBytes(rootDir.absolutePath.toByteArray())
    layout.buildDirectory.set(gradle.gradleUserHomeDir.resolve("local-builds/health-assistant/$checkoutId/app"))
}

val voiceMockDirectory = layout.projectDirectory.dir("build/voice-mock")

android {
    namespace = "kr.health.assistant"
    compileSdk = 35
    defaultConfig {
        applicationId = "kr.health.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }
    if (providers.gradleProperty("voiceMock").orNull == "true") {
        sourceSets.getByName("debug") {
            manifest.srcFile("src/mockDevice/AndroidManifest.xml")
            res.srcDirs("src/mockDevice/res", voiceMockDirectory.dir("res"))
        }
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8)
    }
}

val mockServerRuntime by configurations.creating {
    isCanBeConsumed = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.attribute,
            org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.jvm)
    }
}
configurations.named("testImplementation") { extendsFrom(mockServerRuntime) }

dependencies {
    mockServerRuntime("com.squareup.okhttp3:mockwebserver:4.12.0")
    mockServerRuntime("com.squareup.okhttp3:okhttp-tls:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("junit:junit:4.13.2")
    mockServerRuntime("org.json:json:20240303")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.material3:material3")
}

// Keep the server outside the Gradle process so the device build can run concurrently.
tasks.register("prepareVoiceMock") {
    val tests = tasks.named<Test>("testDebugUnitTest")
    val runtime = files(tests.get().testClassesDirs, mockServerRuntime)
    dependsOn("compileDebugUnitTestKotlin")
    inputs.files(runtime)
    val arguments = voiceMockDirectory.file("server.args")
    outputs.file(arguments)
    doLast {
        val dir = voiceMockDirectory.asFile
        dir.mkdirs()
        val classpath = runtime.asPath.replace('\\', '/')
        arguments.asFile.writeText(
            "-classpath\n\"$classpath\"\nkr.health.assistant.DeviceMockServer\n\"${dir.relativeTo(rootDir).invariantSeparatorsPath}\"\n"
        )
    }
}
