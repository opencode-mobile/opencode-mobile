import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
}

// Release CI injects google-services.json; a clone without it builds Firebase-free.
if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

val releaseArtifactTaskRequested =
    gradle.startParameter.taskNames.any { taskName ->
        taskName.contains("assembleRelease", ignoreCase = true) ||
            taskName.contains("bundleRelease", ignoreCase = true)
    }
val releaseEnvironmentNames =
    listOf(
        "ANDROID_UPLOAD_KEYSTORE_PATH",
        "ANDROID_UPLOAD_STORE_PASSWORD",
        "ANDROID_UPLOAD_KEY_ALIAS",
        "ANDROID_UPLOAD_KEY_PASSWORD",
        "ANDROID_VERSION_CODE",
        "ANDROID_VERSION_NAME",
    )
val releaseEnvironment =
    releaseEnvironmentNames.associateWith { name ->
        providers.environmentVariable(name).orNull?.takeIf(String::isNotBlank)
    }

// A Highlighting Lab build (#872) for App Distribution is signed with the upload key when CI
// provides it, so it installs over earlier distributed builds; locally it stays debug-signed.
val benchmarkArtifactTaskRequested =
    gradle.startParameter.taskNames.any { taskName -> taskName.contains("assembleBenchmark", ignoreCase = true) }
val uploadSigningAvailable =
    releaseEnvironmentNames.filter { it.startsWith("ANDROID_UPLOAD_") }.all { releaseEnvironment[it] != null }

if (releaseArtifactTaskRequested) {
    val missingEnvironment = releaseEnvironment.filterValues { it == null }.keys
    if (missingEnvironment.isNotEmpty()) {
        throw GradleException(
            "Release builds require CI-provided environment variables: " +
                missingEnvironment.sorted().joinToString(", "),
        )
    }
}

val releaseVersionCode = releaseEnvironment.getValue("ANDROID_VERSION_CODE")?.toIntOrNull()
val releaseVersionName = releaseEnvironment.getValue("ANDROID_VERSION_NAME")
val semanticVersionPattern = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?$")
val appVersionFile = rootProject.projectDir.resolve("../VERSION")
val defaultVersionName =
    appVersionFile
        .takeIf { it.isFile }
        ?.readText()
        ?.trim()
        .orEmpty()
if (defaultVersionName.isEmpty() || !Regex("^[0-9]+\\.[0-9]+\\.[0-9]+$").matches(defaultVersionName)) {
    throw GradleException(
        "Repo VERSION must be MAJOR.MINOR.PATCH with integers only (got: '$defaultVersionName').",
    )
}
val verifyCrashlyticsValue =
    providers
        .environmentVariable("ANDROID_VERIFY_CRASHLYTICS")
        .orNull
        ?.takeIf(String::isNotBlank)
        ?.lowercase()
val verifyCrashlytics =
    verifyCrashlyticsValue?.toBooleanStrictOrNull()
        ?: if (verifyCrashlyticsValue == null) {
            false
        } else {
            throw GradleException("ANDROID_VERIFY_CRASHLYTICS must be true or false.")
        }
// Push notifications (#1171): the notification relay's origin, such as https://relay.example.com.
// Release CI passes it; it is never committed. Empty means push is unavailable.
val pushRelayUrl =
    (
        providers.gradleProperty("OPENCODE_PUSH_RELAY_URL").orNull
            ?: providers.environmentVariable("OPENCODE_PUSH_RELAY_URL").orNull
    )?.trim().orEmpty()
if (pushRelayUrl.any { it == '"' || it == '\\' || it.isWhitespace() }) {
    throw GradleException("OPENCODE_PUSH_RELAY_URL must be a plain https origin.")
}
if (releaseArtifactTaskRequested && (releaseVersionCode == null || releaseVersionCode <= 0)) {
    throw GradleException("ANDROID_VERSION_CODE must be a positive integer for release builds.")
}
if (releaseArtifactTaskRequested && !semanticVersionPattern.matches(requireNotNull(releaseVersionName))) {
    throw GradleException(
        "ANDROID_VERSION_NAME must match MAJOR.MINOR.PATCH[-PRERELEASE], for example 0.1.0-internal.1.",
    )
}

ktlint {
    android.set(true)
    ignoreFailures.set(false)
    filter {
        exclude("**/OpenCodeIcons.kt")
        exclude("**/GeneratedSnapshotEvidence/**")
    }
}

// The languages the app is translated into, as res/values-<code> qualifiers. Keep in sync with
// scripts/l10n/languages.mjs; scripts/check-translations.mjs fails when they differ.
val appLanguages =
    listOf(
        "en", "am", "ar", "az", "bg", "bn", "bs", "ca", "cs", "da", "de", "dv", "dz", "el", "es",
        "et", "fa", "fi", "fo", "fr", "hi", "hr", "hu", "hy", "in", "is", "it", "iw", "ja", "ka",
        "km", "ko", "lo", "lt", "lv", "mk", "mn", "ms", "my", "nb", "ne", "nl", "b+pa+Arab", "pl",
        "pt-rBR", "ro", "ru", "si", "sk", "sl", "sq", "sr", "sv", "tg", "th", "tk", "tr", "uk",
        "ur", "uz", "vi", "zh-rCN", "zh-rTW",
    )

/** A res/values-<qualifier> locale ("pt-rBR", "b+pa+Arab", "in") as a BCP-47 tag ("pt-BR", "pa-Arab", "id"). */
fun resourceQualifierToLanguageTag(qualifier: String): String {
    val tag =
        if (qualifier.startsWith("b+")) {
            qualifier.removePrefix("b+").replace('+', '-')
        } else {
            qualifier.replace("-r", "-")
        }
    val legacyLanguageCodes = mapOf("in" to "id", "iw" to "he", "ji" to "yi")
    val language = tag.substringBefore('-')
    return legacyLanguageCodes[language]?.let { it + tag.removePrefix(language) } ?: tag
}

android {
    namespace = "dev.opencode.mobile"
    // Compose 1.13 (BOM 2026.11) requires compile SDK 37.1; hilt-navigation-compose 1.4 needs 37.
    // targetSdk stays 36 so the app does not opt in to new runtime behavior.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    // Pin NDK so release builds can package native debug symbols for Play.
    ndkVersion = "27.2.12479018"
    defaultConfig {
        applicationId = "dev.opencode.mobile"
        minSdk = 24
        targetSdk = 36
        versionCode = releaseVersionCode ?: 1
        versionName = releaseVersionName ?: defaultVersionName
        // The in-app Language setting (#1162) lists exactly the languages above, as BCP-47 tags.
        buildConfigField(
            "String[]",
            "APP_LANGUAGE_TAGS",
            appLanguages.joinToString(prefix = "new String[]{", postfix = "}") { "\"${resourceQualifierToLanguageTag(it)}\"" },
        )
        buildConfigField("String", "PUSH_RELAY_URL", "\"$pushRelayUrl\"")
    }

    lint {
        // A language missing a string, or keeping one gone from English, fails lint too
        // (scripts/check-translations.mjs is the CI gate).
        error += listOf("MissingTranslation", "ExtraTranslation", "MissingQuantity")
        // Unit and instrumented tests are not shipped; lint on them doubled :app's lint time and
        // has reported nothing.
        ignoreTestSources = true
        // Network lookups that slow lint and vary run to run; Dependabot tracks versions.
        disable += listOf("NewerVersionAvailable", "GradleDependency", "AndroidGradlePluginVersion")
        // Release builds skip lintVital (about 100 s of analysis across modules next to R8). Android
        // Checks runs lintDebug, with fatal issues as errors, on every pull request.
        checkReleaseBuilds = false
    }

    signingConfigs {
        if (releaseArtifactTaskRequested || (benchmarkArtifactTaskRequested && uploadSigningAvailable)) {
            create("release") {
                storeFile = file(requireNotNull(releaseEnvironment.getValue("ANDROID_UPLOAD_KEYSTORE_PATH")))
                storePassword = requireNotNull(releaseEnvironment.getValue("ANDROID_UPLOAD_STORE_PASSWORD"))
                keyAlias = requireNotNull(releaseEnvironment.getValue("ANDROID_UPLOAD_KEY_ALIAS"))
                keyPassword = requireNotNull(releaseEnvironment.getValue("ANDROID_UPLOAD_KEY_PASSWORD"))
            }
        }
    }

    androidResources {
        // Lists the app in the system per-app language setting. Needs
        // res/resources.properties for the default (unqualified) locale.
        generateLocaleConfig = true
        // Library (Material, AndroidX) translations are kept only for the app's languages, so a
        // label such as a sheet's drag handle never reads in a language the app isn't in. The
        // debug pseudo-locales stay available for layout checks.
        localeFilters += appLanguages + listOf("en-rXA", "ar-rXB")
    }

    buildTypes {
        debug {
            // en-XA (long text) and ar-XB (right-to-left) pseudo-locales for layout checks.
            isPseudoLocalesEnabled = true
        }
        release {
            isMinifyEnabled = true
            // Resource shrinking stays off until minify is proven on Play-internal.
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
            manifestPlaceholders["crashlyticsVerificationEnabled"] = verifyCrashlytics
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk {
                // Function names for Play / Android Vitals native stacks without FULL size cost.
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            // Play reads the R8 mapping embedded in the AAB; Crashlytics needs its own copy,
            // uploaded by uploadCrashlyticsMappingFileRelease after R8 runs.
            extensions.findByType<CrashlyticsExtension>()?.mappingFileUploadEnabled = true
        }
        // Release-like build for on-device Highlighting Lab numbers (#872): R8 on, not
        // debuggable, Firebase-free like debug, and signed with the debug key unless CI
        // provides the upload key for App Distribution.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            manifestPlaceholders["crashlyticsVerificationEnabled"] = false
            proguardFiles("proguard-benchmark.pro")
            ndk {
                debugSymbolLevel = "NONE"
            }
            // No Crashlytics SDK in this build, so its mapping would never be used.
            extensions.findByType<CrashlyticsExtension>()?.mappingFileUploadEnabled = false
        }
    }
    compileOptions {
        // minSdk 24 has no java.time; desugaring backports it to API 24-25.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        aidl = false
        // BuildConfig.DEBUG gates logcat output and the Ktor Logging plugin (#755).
        buildConfig = true
        shaders = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    sourceSets {
        // What's new (#1027) reads the repo-root release notes as the asset release-notes.json.
        getByName("main") {
            assets.srcDir("../../release-notes")
        }
        // The Highlighting Lab ships in debug and benchmark only; release has a no-op seam.
        getByName("debug") {
            java.srcDir("src/lab/java")
        }
        getByName("benchmark") {
            java.srcDir("src/lab/java")
            // Debug's Firebase-free feedback and observability seams.
            java.srcDir("src/debug/java")
        }
        getByName("testDebug") {
            java.srcDir("src/testLab/java")
        }
        getByName("test") {
            resources.srcDir("../../shared/sse-recovery")
            resources.srcDir("../../shared/feedback")
            resources.srcDir("../../release-notes")
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(project(":markdown-core"))
    implementation(project(":opencode-kit"))
    // The app's own components are to draw with it (#1426). Feature code keeps to the OpenCode… components.
    implementation(project(":design-system"))
    // On-device speech models (#1347): used only behind OnDeviceSpeechGate (API 26 and arm64).
    implementation(project(":voice-engine"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(project(":test-guard"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    // Runs the Room migrations on a real SQLite in JVM tests.
    testImplementation(libs.sqlite.jdbc)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.uiautomator)

    constraints {
        implementation(libs.androidx.navigationevent) {
            because("Compose brings in 1.1.0, which crashes when a back gesture reaches a removed input (#1363)")
        }
    }
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Hilt's transitive kotlin-metadata-jvm stops at metadata 2.2. Kotlin 2.4 needs 2.4.x on the processor classpath.
    ksp(libs.kotlin.metadata.jvm)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.client.auth)
    implementation(libs.ktor.client.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    // QR pairing only. ZXing's QR reader stays in dex; bundled ML Kit barcode
    // scanning would ship a multi-megabyte native model this screen never uses.
    implementation(libs.zxing.core)

    releaseImplementation(platform(libs.firebase.bom))
    releaseImplementation(libs.firebase.crashlytics)
    releaseImplementation(libs.firebase.analytics)
    releaseImplementation(libs.firebase.config)
    releaseImplementation(libs.firebase.appcheck.playintegrity)
    // Push notifications (#1171): FCM delivers the relay's data messages in release builds only.
    releaseImplementation(libs.firebase.messaging)
}

// Every unit test runs under the network block and isolation guard (android/test-guard).
apply(from = rootProject.file("gradle/test-guard.gradle.kts"))

// Unit tests spend most of their time waiting on delays, so separate test JVMs overlap well.
tasks.withType<Test>().configureEach {
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
}
