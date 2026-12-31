plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ktlint)
}

// The design system library: draws the spec in shared/design-system. It knows nothing about the apps in this repo.
android {
    namespace = "dev.opencode.designsystem"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // BuildConfig.DEBUG decides whether a wrong setting key throws.
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        // Tests are not shipped, and lint on them roughly doubled lint time.
        ignoreTestSources = true
        // Network lookups that slow lint and vary run to run; Dependabot tracks versions.
        disable += listOf("NewerVersionAvailable", "GradleDependency", "AndroidGradlePluginVersion")
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.foundation)
    // Only for the system's back, which a Split Pane answers.
    implementation(libs.androidx.activity.compose)
    // Only for the system's date and time pickers.
    implementation(libs.androidx.compose.material3)
    // The system's own ripple, which is what a press looks like off glass.
    implementation(libs.androidx.compose.material.ripple)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(project(":test-guard"))
    testImplementation(libs.kotlinx.coroutines.test)

    // What only a device can say: what a screen reader finds, and what each frame shows.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Every unit test runs under the network block and isolation guard (android/test-guard).
apply(from = rootProject.file("gradle/test-guard.gradle.kts"))

// The tests read these files themselves. Without this Gradle would reuse an old result after a change of the spec.
tasks.withType<Test>().configureEach {
    inputs
        .files(
            listOf("src/main/assets", "src/main/java", "../../shared/design-system").map {
                fileTree(it)
            },
        ).withPathSensitivity(PathSensitivity.RELATIVE)
}

// The pages of the playground show whether Android draws every word a style sets, so they are drawn after each run of these tests.
tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    finalizedBy(":design-system-playground:testDebugUnitTest")
}
