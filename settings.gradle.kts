@file:Suppress("UnstableApiUsage")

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
        google()
        mavenCentral()
        maven { setUrl("https://jitpack.io") }
        // No remote fallback for the source-only diagnostic AAR.
        exclusiveContent {
            forRepository {
                maven {
                    name = "capsuleQuickJsSourceOnly"
                    url = uri(rootDir.resolve("build/quickjs-source-only/maven"))
                    metadataSources {
                        mavenPom()
                        ignoreGradleMetadataRedirection()
                    }
                }
            }
            filter {
                includeVersion("io.github.dokar3", "quickjs-kt-android", "1.0.18-capsule-source-only")
            }
        }
    }
}

// F-Droid doesn't support foojay-resolver plugin
// plugins {
//     id("org.gradle.toolchains.foojay-resolver-convention") version("1.0.0")
// }

rootProject.name = "Capsule"
include(":app")
include(":innertube")
include(":lrclib")
include(":lastfm")
include(":betterlyrics")
include(":kizzy")

// Use a local copy of NewPipe Extractor by uncommenting the lines below.
// We assume, that Velune and NewPipe Extractor have the same parent directory.
// If this is not the case, please change the path in includeBuild().
//
// For this to work you also need to change the implementation in innertube/build.gradle.kts
// to one which does not specify a version.
// From:
//      implementation(libs.newpipe.extractor)
// To:
//      implementation("com.github.teamnewpipe:NewPipeExtractor")
//includeBuild("../NewPipeExtractor") {
//    dependencySubstitution {
//        substitute(module("com.github.teamnewpipe:NewPipeExtractor")).using(project(":extractor"))
//    }
//}
