plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktlint)
}

// DS Playground: shows every component of :design-system in every style. A developer tool; it is never published.
android {
    namespace = "dev.opencode.designsystem.playground"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "dev.opencode.designsystem.playground"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // `drawn-words.txt`: which words of a setting the pages may show.
    sourceSets["main"].resources.srcDir("../design-system/src/test/resources")

    testOptions {
        unitTests.isReturnDefaultValues = true
        // EveryPageIsDrawnTest draws the pages without a device.
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        ignoreTestSources = true
        // Network lookups that slow lint and vary run to run; Dependabot tracks versions.
        disable += listOf("NewerVersionAvailable", "GradleDependency", "AndroidGradlePluginVersion")
    }
}

kotlin {
    jvmToolchain(17)
}

/** The Android that Robolectric runs. Gradle fetches it, since a unit test here may not reach the network. */
val robolectricAndroid: Configuration by configurations.creating { isTransitive = false }

dependencies {
    robolectricAndroid(libs.robolectric.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":design-system"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    constraints {
        implementation(libs.androidx.navigationevent) {
            because("Compose brings in 1.1.0, which crashes when a back gesture reaches a removed input (#1363)")
        }
    }

    testImplementation(libs.junit)
    testImplementation(project(":test-guard"))
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Every unit test runs under the network block and isolation guard (android/test-guard).
apply(from = rootProject.file("gradle/test-guard.gradle.kts"))

val robolectricFolder = layout.buildDirectory.dir("robolectric")
val copyRobolectricAndroid by tasks.registering(Sync::class) {
    from(robolectricAndroid)
    into(robolectricFolder)
}

tasks.withType<Test>().configureEach {
    dependsOn(copyRobolectricAndroid)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", robolectricFolder.get().asFile.absolutePath)
    maxHeapSize = "3g"
}

// The tests read these files themselves. Without this Gradle would reuse an old result after a change of the spec.
tasks.withType<Test>().configureEach {
    inputs.files(listOf("../design-system/src/main/assets").map { fileTree(it) }).withPathSensitivity(PathSensitivity.RELATIVE)
}
