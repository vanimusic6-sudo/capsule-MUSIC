// SPDX-License-Identifier: GPL-3.0-only
pluginManagement {
    // Resolve the same pinned Kotlin plugin directly. The plugin-marker POM
    // has intermittently failed to resolve in otherwise successful APK builds.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.multiplatform") {
                check(requested.version == "2.4.21") { "Unreviewed Kotlin plugin version" }
                useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
            }
        }
    }
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { mavenCentral() }
}
rootProject.name = "capsule-quickjs-wrapper"
