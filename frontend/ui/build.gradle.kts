// As 9 telas, uma por funcionalidade (FR-053).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            api(project(":state"))
            implementation(libs.androidx.lifecycle.viewmodel.compose)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// O plano não prevê testes de UI Compose neste módulo (os testes do frontend são de ViewModel, em
// `state`). O teste Wasm de um módulo Compose exige um binário executável para carregar o Skiko
// (CMP-4906); se testes de UI forem acrescentados aqui, declarar `binaries.executable()` e
// remover este bloco.
tasks
    .matching { it.name.startsWith("checkComposeUiTestConfiguration") || it.name == "wasmJsNodeTest" }
    .configureEach { enabled = false }
