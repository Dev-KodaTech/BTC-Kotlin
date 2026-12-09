// Tema Material 3 claro, tipografia Roboto e componentes de UI comuns.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
            api(libs.compose.material3)
            api(libs.compose.components.resources)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.bitcoins.frontend.core.resources"
}

// Os testes de `core` (ContrastTest, SpokenValuesTest) rodam em `iosSimulatorArm64Test` (CI ou Mac
// Apple Silicon; specs/002-ios-app/plan.md, Estratégia de testes). O teste Wasm continua
// desabilitado: num módulo Compose ele exige um binário executável para carregar o Skiko (CMP-4906).
tasks
    .matching { it.name.startsWith("checkComposeUiTestConfiguration") || it.name == "wasmJsNodeTest" }
    .configureEach { enabled = false }
