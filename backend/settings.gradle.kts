pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    // Provisiona o JDK 25 do jvmToolchain quando ele não está instalado.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "backend"

// /shared é consumido pela coordenada com.bitcoins:shared, substituída pelo build incluído (research.md R-10).
includeBuild("../shared")

include("domain", "application", "infrastructure", "api", "bootstrap")

// Simulação de carga (SC-009); roda contra o ambiente do docker-compose (research.md R-14).
include("load-tests")
