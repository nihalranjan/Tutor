plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

val androidEnabled = gradle.extra["tutor.android"] == true
if (androidEnabled) {
    extra["androidNamespace"] = "app.tutor.core"
    apply(from = rootProject.file("gradle/android-library.gradle"))
}

kotlin {
    jvm("desktop") {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    if (androidEnabled) androidTarget {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }

    // desktop + Android share one "jvmShared" source set for file IO, downloads and JNI.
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
            implementation(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("jvmSharedMain").dependencies {
            api(libs.ktor.client.core)
            implementation(libs.ktor.client.okhttp)
        }
        val desktopTest by getting {
            dependencies { implementation(libs.ktor.client.mock) }
        }
    }
}

// Pass the desktop JNI library to tests when it has been built: ./gradlew :core:desktopTest -Ptutor.llama.lib=/path/libtutor_llama.so
tasks.withType<Test>().configureEach {
    (project.findProperty("tutor.llama.lib") as String?)?.let { systemProperty("tutor.llama.lib", it) }
}
