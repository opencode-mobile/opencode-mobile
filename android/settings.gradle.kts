pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Bytecode-patched markdown-jvm for Android 14-safe List removeFirst/Last.
        // See shared/markdown-core/libs/README.md and Play Console Kotlin incompatibilities.
        exclusiveContent {
            forRepository {
                maven {
                    url = uri("../shared/markdown-core/libs/repo")
                    name = "markdown-jvm-android15-compat"
                }
            }
            filter {
                includeModule("org.jetbrains", "markdown-jvm")
            }
        }
        google()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "OpenCode Mobile"
include(":app")
include(":hexcode")
include(":opencode-kit")
include(":design-system")
include(":design-system-playground")
include(":test-guard")
include(":voice-engine")
project(":voice-engine").projectDir = file("../shared/voice-engine/adapter/android")
include(":markdown-core")
project(":markdown-core").projectDir = file("../shared/markdown-core")
include(":highlight-bench")
project(":highlight-bench").projectDir = file("../shared/highlight-bench")
include(":highlight-core")
project(":highlight-core").projectDir = file("../shared/highlight-core")

val includeScreenshot =
    JavaVersion.current().isCompatibleWith(JavaVersion.VERSION_21) ||
        startParameter.projectProperties["includeScreenshot"] == "true" ||
        startParameter.taskNames.any { name ->
            val n = name.lowercase()
            n.contains("paparazzi") || n.contains(":screenshot")
        }
if (includeScreenshot) {
    include(":screenshot")
}
