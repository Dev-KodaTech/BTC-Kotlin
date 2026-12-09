pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

plugins {
    // Provisiona o JDK 25 do jvmToolchain quando ele não está instalado.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "frontend"

// /shared é consumido pela coordenada com.bitcoins:shared, substituída pelo build incluído (research.md R-10).
includeBuild("../shared")

include("core", "data", "state", "ui", "app", "ios-ui", "ios-app")
