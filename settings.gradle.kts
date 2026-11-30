rootProject.name = "tutor"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

// Android modules are included only when an Android SDK is available, so the desktop app
// and the server can be built on machines (and CI runners) without the Android SDK.
val androidSdkAvailable = !System.getenv("ANDROID_HOME").isNullOrBlank() ||
    !System.getenv("ANDROID_SDK_ROOT").isNullOrBlank() ||
    file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") }
gradle.extra["tutor.android"] = androidSdkAvailable

include(":core")
include(":app")
include(":server")
if (androidSdkAvailable) include(":androidApp")
