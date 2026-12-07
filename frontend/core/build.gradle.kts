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
            api(libs.shared)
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

// O plano não prevê testes de UI Compose neste módulo (os testes do frontend são de ViewModel, em
// `state`). O teste Wasm de um módulo Compose exige um binário executável para carregar o Skiko
// (CMP-4906); se testes de UI forem acrescentados aqui, declarar `binaries.executable()` e
// remover este bloco.
tasks
    .matching { it.name.startsWith("checkComposeUiTestConfiguration") || it.name == "wasmJsNodeTest" }
    .configureEach { enabled = false }
