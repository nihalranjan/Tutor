import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
}

val androidEnabled = gradle.extra["tutor.android"] == true
if (androidEnabled) {
    extra["androidNamespace"] = "app.tutor.app"
    apply(from = rootProject.file("gradle/android-library.gradle"))
}

kotlin {
    jvm("desktop") { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    if (androidEnabled) androidTarget { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

    // Desktop and Android are both JVM: the UI lives in one "jvmShared" source set so it can use
    // java.io and the JNI engine from :core directly.
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmShared") {
                withJvm()
                withAndroidTarget()
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.kotlinx.coroutines.core)
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.ktor.client.okhttp)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(compose.desktop.uiTestJUnit4)
                implementation(compose.desktop.currentOs)
                implementation(project(":server"))
                implementation(libs.ktor.server.netty)
            }
        }
        if (androidEnabled) {
            val androidMain by getting {
                dependencies {
                    implementation(libs.kotlinx.coroutines.android)
                    // OkHttp 5 needs compileSdk 37; the platform HTTP engine is enough here.
                    implementation(libs.ktor.client.android)
                }
            }
        }
    }
}

// ---- Desktop native library (llama.cpp JNI) -------------------------------------------------
val nativeBuildDir = layout.buildDirectory.dir("native")
val configureNative by tasks.registering(Exec::class) {
    group = "native"
    description = "Configures the llama.cpp JNI library with CMake."
    inputs.file(rootProject.file("native/CMakeLists.txt"))
    outputs.file(nativeBuildDir.map { it.file("CMakeCache.txt") })
    commandLine("cmake", "-S", rootProject.file("native").absolutePath, "-B", nativeBuildDir.get().asFile.absolutePath, "-DCMAKE_BUILD_TYPE=Release")
}
val buildNative by tasks.registering(Exec::class) {
    group = "native"
    description = "Builds libtutor_llama for this desktop OS."
    dependsOn(configureNative)
    inputs.dir(rootProject.file("native/src"))
    outputs.dir(nativeBuildDir)
    commandLine("cmake", "--build", nativeBuildDir.get().asFile.absolutePath, "--target", "tutor_llama", "--config", "Release", "--parallel")
}

compose.desktop {
    application {
        mainClass = "app.tutor.app.MainKt"
        jvmArgs += listOf("-Djava.library.path=${nativeBuildDir.get().asFile.absolutePath}")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Tutor"
            packageVersion = "1.0.0"
        }
    }
}

tasks.matching { it.name == "run" }.configureEach { dependsOn(buildNative) }

// Screenshots of every screen, rendered headless, for design review: ./gradlew :app:desktopTest
tasks.withType<Test>().configureEach {
    systemProperty("tutor.screenshots", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
}
