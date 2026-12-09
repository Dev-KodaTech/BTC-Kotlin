// Cliente Ktor, chamadas por rota e conversão de toda falha em resultado.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.shared)
            api(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
        }
        wasmJsMain.dependencies {
            // Motor Fetch API do navegador (research.md R-03).
            implementation(libs.ktor.client.js)
        }
        iosMain.dependencies {
            // Motor NSURLSession, sem cache em disco (specs/002-ios-app/research.md R-09 e R-13).
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
