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
        // Matching observed bytes from independent DEV and TEST builds of
        // c48ae0f. This is a drift check, not publisher authentication.
        val expectedCompiler = mapOf(
            "org.jetbrains.kotlin:kotlin-build-tools-api:2.4.21" to "c5cd6a49bd072b529ae10809111c16a7aa0f92147e95d288354017fd65799461",
            "org.jetbrains.kotlin:kotlin-build-tools-compat:2.4.21" to "9e71ba89b6d26e46a087d4f8b64bc2f0a774282ea779fc08b26527d0a80d4fe8",
            "org.jetbrains.kotlin:kotlin-build-tools-cri-impl:2.4.21" to "d1849f9b98033f5333905409074ca90e6a0e17258cd0eb8befa47d795e695841",
            "org.jetbrains.kotlin:kotlin-build-tools-impl:2.4.21" to "3152b3e1fbaa4d48f3681734a2c0efc438359a48c8a3c5cac00d874670de1377",
            "org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.21" to "ef19419c765e7ac8404465fa026ca8fc4dbb8a822de0fc79aa53c8dce29f1d02",
            "org.jetbrains.kotlin:kotlin-compiler-runner:2.4.21" to "75cd5956405697559e6925ebc5808449a2e12002d4f017275281ad3d4c0c7985",
            "org.jetbrains.kotlin:kotlin-daemon-client:2.4.21" to "095903c4c4713bf91a562d226d7ba0464cf5424e76342d487deec494451ab29b",
            "org.jetbrains.kotlin:kotlin-daemon-embeddable:2.4.21" to "7b3ef24674e5bcffcadfc4e43202ea314194939ecbcdd90a4770b2f1b04e0d07",
            "org.jetbrains.kotlin:kotlin-reflect:1.6.10" to "3277ac102ae17aad10a55abec75ff5696c8d109790396434b496e75087854203",
            "org.jetbrains.kotlin:kotlin-script-runtime:2.4.21" to "a658cf5902a1525a06c264a5e42b437e97a6679ddeef8ca641246f270cf6a013",
            "org.jetbrains.kotlin:kotlin-stdlib:2.4.21" to "bd8250210584cb659847dce9cda660f8e9906e5def7fbebcea93dc6dcb6a88a3",
            "org.jetbrains.kotlin:kotlin-tooling-core:2.4.21" to "5fc5db083803232857408ed5c25bcc307c703b04bdef6cb2c34ebf4db611a622",
            "org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.8.0" to "9860906a1937490bf5f3b06d2f0e10ef451e65b95b269f22daf68a3d1f5065c5",
            "org.jetbrains:annotations:13.0" to "ace2a10dc8e2d5fd34925ecac03e4988b2c0f851650c94b8cef49ba1bd111478",
        )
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
            val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(coordinate in expectedCompiler && hash == expectedCompiler.getValue(coordinate)) {
                "Unexpected or changed compiler artifact: $coordinate"
            }
            compiler[coordinate] = hash
        }
        check(compiler.keys == expectedCompiler.keys) {
            "Incomplete pinned Kotlin compiler classpath"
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
