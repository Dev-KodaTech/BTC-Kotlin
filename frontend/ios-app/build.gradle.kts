// Framework estático consumido por frontend/iosApp; composição manual, UIKit e Network.framework só
// aqui (Constitution I; specs/002-ios-app/research.md R-03).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "BitcoinsApp"
            isStatic = true
        }
    }

    sourceSets {
        iosMain.dependencies {
            implementation(project(":ios-ui"))
        }
    }
}
