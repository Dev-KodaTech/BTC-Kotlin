import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

val ktlintEngine: String =
    libs.versions.ktlint.engine
        .get()
val composeRules = libs.compose.rules.ktlint
val detektConfig = file("config/detekt/detekt.yml")

allprojects {
    group = "com.bitcoins"
    version = "0.1.0"
}

// Lint em todos os módulos, ligado à tarefa `check` (research.md R-04).
allprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    apply(plugin = "dev.detekt")

    configure<KtlintExtension> {
        version.set(ktlintEngine)
        // Código gerado (Compose Resources) fica fora do lint.
        filter {
            exclude { it.file.path.contains("${File.separator}build${File.separator}") }
        }
    }

    dependencies {
        "ktlintRuleset"(composeRules)
    }

    configure<DetektExtension> {
        buildUponDefaultConfig = true
        allRules = false
        config.setFrom(detektConfig)
        // Em KMP a tarefa `detekt` analisa todos os source sets (commonMain, wasmJsMain, testes).
        source.setFrom("src")
    }

    tasks.matching { it.name == "check" }.configureEach {
        dependsOn("detekt")
    }
}

// Alvos por módulo (specs/002-ios-app/plan.md, Structure Decision): wasmJs na web; iosArm64 e
// iosSimulatorArm64 no iOS. Sem iosX64: o Compose 1.13.0 não publica o alvo (research.md R-01).
// O código fica em commonMain para não impedir outros alvos.
val webModules = setOf("core", "data", "state", "ui", "app")
val iosModules = setOf("core", "data", "state", "ios-ui", "ios-app")

subprojects {
    plugins.withId("org.jetbrains.kotlin.multiplatform") {
        configure<KotlinMultiplatformExtension> {
            jvmToolchain(25)

            if (project.name in webModules) {
                @OptIn(ExperimentalWasmDsl::class)
                wasmJs {
                    browser {
                        // Os testes rodam no Node (wasmJsNodeTest); o navegador não é exigido no CI.
                        testTask { enabled = false }
                    }
                    nodejs()
                }
            }

            if (project.name in iosModules) {
                iosArm64()
                iosSimulatorArm64()
            }
        }

        // Simulador dos testes nativos, sobrescrevível com -PiosSimulatorDevice (research.md R-07).
        tasks.withType<KotlinNativeSimulatorTest>().configureEach {
            device.set(providers.gradleProperty("iosSimulatorDevice").orElse("iPhone 17"))
        }
    }

    // No CI só o log fica visível: a falha sai com mensagem e pilha completas (no Compose UI Test,
    // a mensagem traz a árvore de semântica da tela).
    tasks.withType<AbstractTestTask>().configureEach {
        testLogging {
            events("failed")
            exceptionFormat = TestExceptionFormat.FULL
            showStandardStreams = false
        }
    }
}
