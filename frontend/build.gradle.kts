import dev.detekt.gradle.extensions.DetektExtension
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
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

// Alvo único: wasmJs. O código fica em commonMain para não impedir outros alvos (plan.md).
subprojects {
    plugins.withId("org.jetbrains.kotlin.multiplatform") {
        configure<KotlinMultiplatformExtension> {
            jvmToolchain(25)

            @OptIn(ExperimentalWasmDsl::class)
            wasmJs {
                browser {
                    // Os testes rodam no Node (wasmJsNodeTest); o navegador não é exigido no CI.
                    testTask { enabled = false }
                }
                nodejs()
            }
        }
    }
}
