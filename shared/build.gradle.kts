import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

group = "com.bitcoins"
version = "0.1.0"

val jsJodaTimezone: String =
    libs.versions.js.joda.timezone
        .get()
val ktlintEngine: String =
    libs.versions.ktlint.engine
        .get()

kotlin {
    jvmToolchain(25)

    jvm()

    // Alvos iOS do aplicativo (specs/002-ios-app/research.md R-01; sem iosX64).
    iosArm64()
    iosSimulatorArm64()

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            // Os testes de Wasm rodam no Node (wasmJsNodeTest); o navegador não é exigido no CI.
            testTask { enabled = false }
        }
        nodejs()
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        wasmJsMain.dependencies {
            // Banco de fusos para TimeZone.of("America/Sao_Paulo") no Wasm (research.md R-03).
            implementation(npm("@js-joda/timezone", jsJodaTimezone))
        }
    }
}

ktlint {
    version.set(ktlintEngine)
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(file("config/detekt/detekt.yml"))
    source.setFrom("src")
}

tasks.named("check") {
    dependsOn("detekt")
}
