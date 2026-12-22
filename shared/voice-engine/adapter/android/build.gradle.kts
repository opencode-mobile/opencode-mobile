plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ktlint)
}

// On-device dictation on Android: transcribe.cpp (ggml) with Parakeet, Whisper and Silero VAD, built from source into
// one JNI library (src/main/cpp/, adapted from Hex's), plus Android's own recognizer. The models it runs are listed in
// src/main/assets/lab/models.json. The speech lab's test clips are in src/lab/assets, outside the library's own assets so
// they don't ship in OpenCode Mobile: Hex Code and this module's instrumented test add them. This is a standalone library: it must not depend on an app's code, resources or
// package name, so OpenCode Mobile can use it as well as Hex Code.
android {
    namespace = "dev.opencode.voiceengine"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    ndkVersion = "27.2.12479018"

    defaultConfig {
        minSdk = 26
        // Only arm64 phones run the native library; elsewhere the engine reports speech as not supported.
        ndk { abiFilters += "arm64-v8a" }
        // NativeEngineTest runs the engines on a phone or arm64 emulator, with models pushed to /data/local/tmp/ve/.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        externalNativeBuild.cmake {
            arguments += listOf("-DANDROID_STL=c++_static", "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON")
        }
        // Keeps the JNI entry points' classes and methods by name in apps that shrink their code.
        consumerProguardFiles("consumer-rules.pro")
    }

    sourceSets["androidTest"].assets.srcDir("src/lab/assets")

    // Tests are not shipped; linting them only adds CI time.
    lint {
        ignoreTestSources = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.annotation)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
