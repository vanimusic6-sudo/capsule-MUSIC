// SPDX-License-Identifier: GPL-3.0-only
import java.security.MessageDigest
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
// The same two runtime artifacts already pinned by the APK verification task
// must match BEFORE the independently built Android wrapper is compiled.
// Observed hashes detect unexpected changes; they are not publisher signatures.
val verifyWrapperCompileClasspath = tasks.register("verifyWrapperCompileClasspath") {
    val evidence = wrapperOutput.resolve("compile-classpath.txt")
    val inventory = wrapperOutput.resolve("compile-classpath-all.txt")
    val compilerInventory = wrapperOutput.resolve("compiler-classpath.txt")
    // Reverify actual bytes on every invocation, not a stale Gradle task result.
    outputs.files(evidence, inventory, compilerInventory)
    outputs.upToDateWhen { false }
    doLast {
        // Remove stale evidence before resolving or verifying dependencies.
        for (file in listOf(evidence, inventory, compilerInventory)) {
            if (file.exists()) check(file.delete()) { "Cannot remove stale wrapper evidence" }
        }
        val expected = mapOf(
            "org.jetbrains.kotlin:kotlin-stdlib:2.4.21" to "bd8250210584cb659847dce9cda660f8e9906e5def7fbebcea93dc6dcb6a88a3",
            "org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0" to "d1d75aa01dffbb4d1c520e67e4c4e7f5f6174718e7cb4632412503f2f0e604fa",
        )
        // Identical complete inventories in independently built DEV and TEST.
        // An observed hash detects drift, not publisher authenticity.
        val completeExpected = expected + ("org.jetbrains:annotations:23.0.0" to "7b0f19724082cbfcbc66e5abea2b9bc92cf08a1ea11e191933ed43801eb3cd05")
        val observed = linkedMapOf<String, String>()
        for (artifact in configurations.getByName("jvmCompileClasspath").resolvedConfiguration.resolvedArtifacts) {
            val id = artifact.moduleVersion.id
            val coordinate = "${id.group}:${id.name}:${id.version}"
            check(coordinate.matches(Regex("[A-Za-z0-9_.+-]+:[A-Za-z0-9_.+-]+:[A-Za-z0-9_.+-]+")) &&
                coordinate !in observed) { "Invalid or duplicate wrapper compile artifact: $coordinate" }
            check(coordinate in completeExpected) { "Unexpected wrapper compile artifact: $coordinate" }
            check(artifact.file.isFile && artifact.file.extension == "jar") {
                "Unexpected wrapper compile artifact type: $coordinate"
            }
            val digest = MessageDigest.getInstance("SHA-256")
            artifact.file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(hash == completeExpected.getValue(coordinate)) {
                "Wrapper compile dependency checksum mismatch: $coordinate"
            }
            observed[coordinate] = hash
        }
        check(observed.keys == completeExpected.keys) { "Incomplete pinned wrapper compile classpath" }
        wrapperOutput.mkdirs()
        evidence.writeText(observed.filterKeys { it in expected }.toSortedMap().entries.joinToString("\n", postfix = "\n") {
            "${it.key}=${it.value}"
        }, Charsets.US_ASCII)
        inventory.writeText(observed.toSortedMap().entries.joinToString("\n", postfix = "\n") {
            "${it.key}=${it.value}"
        }, Charsets.US_ASCII)
        // Collect the compiler runtime classpath separately. This is an
        // observation, not a verified publisher signature or hash allowlist.
        val compiler = linkedMapOf<String, String>()
        for (artifact in configurations.getByName("kotlinCompilerClasspath").resolvedConfiguration.resolvedArtifacts) {
            val id = artifact.moduleVersion.id
            val coordinate = "${id.group}:${id.name}:${id.version}"
            check(coordinate.matches(Regex("[A-Za-z0-9_.+-]+:[A-Za-z0-9_.+-]+:[A-Za-z0-9_.+-]+")) &&
                coordinate !in compiler && artifact.file.isFile && artifact.file.extension == "jar") {
                "Invalid compiler artifact: $coordinate"
            }
            val digest = MessageDigest.getInstance("SHA-256")
            artifact.file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            compiler[coordinate] = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }
        check("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.21" in compiler) {
            "Missing pinned Kotlin compiler coordinate"
        }
        compilerInventory.writeText(compiler.toSortedMap().entries.joinToString("\n", postfix = "\n") {
            "${it.key}=${it.value}"
        }, Charsets.US_ASCII)
        compiler.toSortedMap().forEach { (coordinate, hash) ->
            logger.lifecycle("QuickJS compiler observation: $coordinate sha256=$hash")
        }
        logger.lifecycle("Verified complete pinned wrapper compile classpath: ${observed.size} artifacts")
        observed.toSortedMap().forEach { (coordinate, hash) ->
            logger.lifecycle("QuickJS wrapper compile observation: $coordinate sha256=$hash")
        }
    }
}
tasks.named("compileKotlinJvm") {
    dependsOn(verifyWrapperCompileClasspath)
}
tasks.named<Jar>("jvmJar") {
    dependsOn(verifyWrapperCompileClasspath)
    archiveFileName.set("classes.jar")
    destinationDirectory.set(wrapperOutput)
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "11"
    targetCompatibility = "11"
}
