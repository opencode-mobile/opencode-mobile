plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.paparazzi)
}

android {
    // Same namespace as :app so shared sources resolve dev.opencode.mobile.R.
    namespace = "dev.opencode.mobile"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        minSdk = 24
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        aidl = false
        buildConfig = false
        shaders = false
    }
    sourceSets {
        getByName("main") {
            java.srcDir("../app/src/main/java/dev/opencode/mobile/theme")
            java.srcDir("../app/src/main/java/dev/opencode/mobile/ui/icons")
            java.srcDir("../app/src/main/java/dev/opencode/mobile/ui/sessionchat/failure")
            java.srcDir("../app/src/main/java/dev/opencode/mobile/ui/components/layout")
            java.srcDir("../app/src/main/java/dev/opencode/mobile/ui/keyboard")
            java.srcDir("../app/src/main/java/dev/opencode/mobile/ui/text")
            java.srcDir("../app/src/main/java/dev/opencode/mobile/domain/text")
            java.srcDir("build/generated/appearancePreferences")
            assets.srcDir("../app/src/main/assets")
            res.srcDir("../app/src/main/res")
        }
    }
}

kotlin {
    jvmToolchain(21)
}

// theme/ reads Mode and text sizes from AppearancePreferences; copy that one file instead of the
// whole preferences package, which pulls in app-only code.
val syncAppearancePreferences by tasks.registering(Sync::class) {
    from("../app/src/main/java/dev/opencode/mobile/domain/preferences/AppearancePreferences.kt")
    into("build/generated/appearancePreferences")
}
tasks.named("preBuild") { dependsOn(syncAppearancePreferences) }

// recordPaparazziDebug is for throwaway snapshot evidence only.
// Do not add verifyPaparazzi* to check or Android Checks, and do not let
// testDebugUnitTest pick up gitignored snapshot tests on CI.
tasks.matching { it.name.startsWith("verifyPaparazzi") }.configureEach {
    enabled = false
}
val paparazziRequested =
    gradle.startParameter.taskNames.any { taskName ->
        taskName.contains("Paparazzi", ignoreCase = true)
    }
tasks.matching { it.name.startsWith("test") && it.name.contains("UnitTest") }.configureEach {
    enabled = paparazziRequested
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":opencode-kit"))
    testImplementation(libs.junit)
}
