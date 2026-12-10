// SPDX-License-Identifier: GPL-3.0-only
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.jvm.tasks.Jar
import org.gradle.api.tasks.compile.JavaCompile

plugins {
    kotlin("multiplatform") version "2.4.21"
}

val reviewedSource = file(providers.gradleProperty("quickjsReviewedSource").get())
val wrapperOutput = file(providers.gradleProperty("quickjsWrapperOutput").get())
kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
    sourceSets {
        val commonMain by getting {
            kotlin.setSrcDirs(listOf(reviewedSource.resolve("src/commonMain/kotlin")))
            dependencies {
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            }
        }
        // Preserve upstream's expect/actual refinement: NativeLibraryLoader
        // is declared in jniMain and implemented in the Android source set.
        val jniMain by creating {
            dependsOn(commonMain)
            kotlin.setSrcDirs(listOf(reviewedSource.resolve("src/jniMain/kotlin")))
        }
        val jvmMain by getting {
            dependsOn(jniMain)
            // Android implementation uses only Java/Kotlin APIs, not android.jar.
            // Never compile the desktop native library loader into the APK.
            kotlin.setSrcDirs(listOf(reviewedSource.resolve("src/androidMain/kotlin")))
        }
    }
}
tasks.named<Jar>("jvmJar") {
    archiveFileName.set("classes.jar")
    destinationDirectory.set(wrapperOutput)
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "11"
    targetCompatibility = "11"
}
