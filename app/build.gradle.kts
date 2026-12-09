import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties
import java.security.MessageDigest
import java.nio.file.Files
import com.android.build.api.variant.ResValue

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
}

// Android supplies org.json. JSON-java has a different JSONException hierarchy;
// packaging it lets R8 produce code that ART rejects against the boot class.
configurations.configureEach {
    exclude(group = "org.json", module = "json")
}

// QuickJS Android JNI binaries cannot be loaded by the desktop test JVM.
// Use the upstream JVM artifact only for unit-test runtime classpaths.
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("io.github.dokar3:quickjs-kt-android"))
            .using(module("io.github.dokar3:quickjs-kt-jvm:1.0.18"))
    }
}

tasks.register("verifyAndroidJsonRuntime") {
    doLast {
        val conflicts = configurations.getByName("universalReleaseRuntimeClasspath")
            .resolvedConfiguration.resolvedArtifacts.filter {
                it.moduleVersion.id.group == "org.json" && it.name == "json"
            }
        check(conflicts.isEmpty()) { "Desktop org.json must not enter the Android runtime: $conflicts" }
        logger.lifecycle("Android JSON runtime verified: platform org.json only")
        val release = configurations.getByName("universalReleaseRuntimeClasspath")
        val experimentalNative = release.incoming.resolutionResult.allComponents.filter {
            val id = it.moduleVersion
            id != null && (id.group == "io.github.dokar3" && id.name.startsWith("quickjs-kt"))
        }
        check(experimentalNative.isEmpty()) { "Experimental QuickJS must not enter production runtime" }
        logger.lifecycle("Production runtime verified: no QuickJS-KT dependency")
    }
}

// Check the actual selected artifacts, not just the dependency declarations.
// Only ARM64 diagnostic CI calls this task; normal release builds never need
// the locally generated experimental Maven repository.
tasks.register("verifyQuickJsDiagnosticClasspath") {
    doLast {
        val androidCoordinate = "io.github.dokar3:quickjs-kt-android:1.0.18-capsule-source-only"
        val jvmCoordinate = "io.github.dokar3:quickjs-kt-jvm:1.0.18"
        val preparedAar = rootProject.file(
            "build/quickjs-source-only/maven/io/github/dokar3/quickjs-kt-android/" +
                "1.0.18-capsule-source-only/quickjs-kt-android-1.0.18-capsule-source-only.aar"
        )
        check(preparedAar.isFile) { "Prepared QuickJS Android AAR is missing" }
        // Trust on first observation: DEV 48348531406 and TEST 48348531379
        // recorded identical bytes. This detects drift, not publisher authenticity.
        val observedHashes = mapOf(
            "org.jetbrains.kotlin:kotlin-stdlib:2.4.21" to "bd8250210584cb659847dce9cda660f8e9906e5def7fbebcea93dc6dcb6a88a3",
            "org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0" to "d1d75aa01dffbb4d1c520e67e4c4e7f5f6174718e7cb4632412503f2f0e604fa",
            "io.github.dokar3:quickjs-kt-jvm:1.0.18" to "b2267ce5e9186c5815747e3849af1bb9632d93c707100c963adf7653d24eb7d3",
        )
        val runtimeCoordinates = observedHashes.keys - jvmCoordinate
        val expected = mapOf(
            "arm64DebugRuntimeClasspath" to setOf(androidCoordinate),
            "arm64DevReleaseRuntimeClasspath" to setOf(androidCoordinate),
            "arm64DebugUnitTestRuntimeClasspath" to setOf(jvmCoordinate),
        )
        for ((name, required) in expected) {
            // Resolving artifacts also fails when a dependency cannot be resolved.
            val artifacts = configurations.getByName(name)
                .resolvedConfiguration.resolvedArtifacts
            val selected = artifacts.map { it.moduleVersion.id }
                .filter { it.group == "io.github.dokar3" && it.name.startsWith("quickjs-kt") }
                .map { "${it.group}:${it.name}:${it.version}" }.toSet()
            check(selected == required) {
                "Unexpected QuickJS artifacts in $name: $selected (expected $required)"
            }
            logger.lifecycle("QuickJS classpath verified: $name = $selected")
            // Inventory the wrapper and its two declared runtime dependencies.
            // Published artifacts must match the reviewed CI baseline.
            // The rebuilt Android AAR is verified by the separate packaging checks.
            val observed = artifacts.filter {
                val id = it.moduleVersion.id
                (id.group == "io.github.dokar3" && id.name.startsWith("quickjs-kt")) ||
                    (id.group == "org.jetbrains.kotlin" && id.name == "kotlin-stdlib") ||
                    (id.group == "org.jetbrains.kotlinx" && id.name == "kotlinx-coroutines-core-jvm")
            }
            val expectedCoordinates = required + runtimeCoordinates
            val actualCoordinates = observed.map {
                val id = it.moduleVersion.id
                "${id.group}:${id.name}:${id.version}"
            }
            check(actualCoordinates.size == expectedCoordinates.size &&
                actualCoordinates.toSet() == expectedCoordinates) {
                "Unexpected diagnostic dependency artifacts in $name: $actualCoordinates"
            }
            for (artifact in observed.sortedBy {
                val id = it.moduleVersion.id
                "${id.group}:${id.name}:${id.version}:${it.file.name}"
            }) {
                val digest = MessageDigest.getInstance("SHA-256")
                artifact.file.inputStream().buffered().use { input ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                }
                val hash = digest.digest().joinToString("") {
                    "%02x".format(it.toInt() and 0xff)
                }
                val id = artifact.moduleVersion.id
                val coordinate = "${id.group}:${id.name}:${id.version}"
                if (coordinate == androidCoordinate) {
                    check(Files.mismatch(artifact.file.toPath(), preparedAar.toPath()) == -1L) {
                        "Resolved QuickJS Android AAR differs from this build's prepared artifact in $name"
                    }
                    logger.lifecycle("QuickJS prepared AAR bytes verified: $name")
                } else {
                    val expectedHash = observedHashes.getValue(coordinate)
                    check(hash == expectedHash) {
                        "Diagnostic dependency digest changed in $name: $coordinate; review required"
                    }
                }
                logger.lifecycle(
                    "QuickJS dependency observation: $name ${id.group}:${id.name}:${id.version} " +
                        "${artifact.file.name} sha256=$hash"
                )
            }
        }
    }
}

/**
 * The commit this APK was built from, or "unknown" outside a git checkout.
 *
 * Captures from the field arrive with no way to tell which build produced them, and that has
 * already cost a clean answer: a capture showing exactly the improvement a change predicted could
 * not be credited to it, because nothing in the log said whether the change was in the build.
 * Read through the Gradle provider API so it does not defeat the configuration cache.
 */
val gitCommit: String =
    providers
        .exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
            isIgnoreExitValue = true
        }.standardOutput
        .asText
        .map { it.trim() }
        .orElse("")
        .get()
        .ifEmpty { "unknown" }

val localProperties = Properties()
val capsuleApplicationId = providers.gradleProperty("capsuleApplicationId").get()
val capsuleCt2Enabled = providers.gradleProperty("capsuleCt2Enabled").orNull == "true"
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

android {
    namespace = "com.nikhil.yt"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = capsuleApplicationId
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.1.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        val lastfmApiKey =
            localProperties.getProperty("LASTFM_API_KEY")
                ?: System.getenv("LASTFM_API_KEY")
                ?: ""
        // Public APKs must never embed app secrets: every BuildConfig field
        // becomes visible after APK decompilation. The Last.fm secret and the
        // disabled online Together bearer token need a server-side design.
        buildConfigField("String", "LASTFM_API_KEY", "\"$lastfmApiKey\"")
        buildConfigField("String", "LASTFM_SECRET", "\"\"")
        buildConfigField("String", "TOGETHER_BEARER_TOKEN", "\"\"")

        buildConfigField("boolean", "CAPSULE_CT2_ENABLED", capsuleCt2Enabled.toString())
        buildConfigField("String", "GIT_COMMIT", "\"$gitCommit\"")
        buildConfigField("String", "CAPSULE_RELEASE_PACKAGE", "\"$capsuleApplicationId\"")
    }

    if (capsuleCt2Enabled) {
        // The native library is prepared before Gradle by native/ctranslate2-jni/build.sh.
        // Android SourceSet accepts a concrete directory, not a Gradle Provider.
        sourceSets.getByName("main").jniLibs.srcDir(layout.buildDirectory.dir("generated/ct2/jniLibs").get().asFile)
    }
    flavorDimensions += "abi"
    productFlavors {
        create("universal") {
            dimension = "abi"
            ndk {
                abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            }
            buildConfigField("String", "ARCHITECTURE", "\"universal\"")
        }
        create("arm64") {
            dimension = "abi"
            ndk { abiFilters += "arm64-v8a" }
            buildConfigField("String", "ARCHITECTURE", "\"arm64\"")
        }
        create("armeabi") {
            dimension = "abi"
            ndk { abiFilters += "armeabi-v7a" }
            buildConfigField("String", "ARCHITECTURE", "\"armeabi\"")
        }
        create("x86") {
            dimension = "abi"
            ndk { abiFilters += "x86" }
            buildConfigField("String", "ARCHITECTURE", "\"x86\"")
        }
        create("x86_64") {
            dimension = "abi"
            ndk { abiFilters += "x86_64" }
            buildConfigField("String", "ARCHITECTURE", "\"x86_64\"")
        }
    }

    signingConfigs {
        create("release") {
            val keystoreFile = file("keystore/release.keystore")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = System.getenv("STORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
        // Never reuse the official keystore for ordinary development builds.
        // CI requires the persistent CAPSULE_DEV_* key. Never generate an
        // ephemeral identity or fall back to the production signer.
        create("developmentRelease") {
            val keystoreFile = file("keystore/development-release.keystore")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = System.getenv("DEV_STORE_PASSWORD")
                keyAlias = System.getenv("DEV_KEY_ALIAS")
                keyPassword = System.getenv("DEV_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
        create("devRelease") {
            // Identical R8/resource shrinking to the real release, but
            // installable side-by-side with the locally signed official app.
            initWith(getByName("release"))
            applicationIdSuffix = ".unstable.dev"
            versionNameSuffix = "-unstable-dev"
            isDebuggable = false
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("developmentRelease")
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    // Built-in Kotlin source sets: only diagnostic variants see the JNI worker.
    sourceSets.configureEach {
        when (name) {
            "debug", "devRelease" -> kotlin.srcDir("src/quickjsExperiment/kotlin")
            "testDebug", "testDevRelease" -> kotlin.srcDir("src/quickjsExperimentTest/kotlin")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = false
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        lintConfig = file("lint.xml")
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = false
    }

    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
            keepDebugSymbols += listOf(
                "**/libandroidx.graphics.path.so",
                "**/libdatastore_shared_counter.so",
                // The APK byte-for-byte verification requires the unmodified candidate.
                "**/libquickjs.so"
            )
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/CONTRIBUTORS.md"
            excludes += "META-INF/LICENSE.md"
        }
    }
}

// Static shortcut XML is not a manifest: ${applicationId} is not expanded there.
// Resolve its package/actions from the final variant, including DEV/TEST suffixes.
androidComponents {
    onVariants { variant ->
        for ((name, suffix) in mapOf(
            "capsule_application_id" to "",
            "capsule_action_search" to ".action.SEARCH",
            "capsule_action_library" to ".action.LIBRARY",
        )) {
            variant.resValues.put(
                variant.makeResValueKey("string", name),
                variant.applicationId.map { ResValue(it + suffix, "Variant install identity") },
            )
        }
    }
}

if (capsuleCt2Enabled) {
    tasks.named("preBuild").configure {
        doFirst {
            check(layout.buildDirectory.file("generated/ct2/jniLibs/arm64-v8a/libcapsulespm.so").get().asFile.isFile) {
                "Run native/ctranslate2-jni/build.sh before enabling capsuleCt2Enabled"
            }
        }
    }
}

kotlin {
    jvmToolchain(21)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    constraints {
        implementation(libs.wire.runtime) {
            because("Fix GHSA-9rm7-3qhh-h2mc: untrusted protobuf length overflow")
        }
    }
    // CPU interpreter for the official OPUS-MT Tiny TFLite model (Apache-2.0).
    implementation("com.google.ai.edge.litert:litert:1.4.2")
    implementation(libs.guava)
    implementation(libs.coroutines.guava)
    implementation(libs.concurrent.futures)

    implementation(libs.activity)
    implementation(libs.navigation)
    implementation(libs.hilt.navigation)
    implementation(libs.datastore)
    implementation(libs.work.runtime)

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.util)
    compileOnly("androidx.compose.ui:ui-tooling-preview:${libs.versions.compose.get()}")
    debugImplementation("androidx.compose.ui:ui-tooling-preview:${libs.versions.compose.get()}")
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.animation)
    implementation(libs.compose.animation.core)
    implementation(libs.compose.reorderable)

    implementation(libs.viewmodel)
    implementation(libs.viewmodel.compose)

    implementation(libs.material3)
    implementation(libs.palette)
    implementation(libs.multiplatform.markdown)

    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)

    implementation(libs.shimmer)

    implementation(libs.bundles.media3.playback)

    implementation(libs.squigglyslider)

    implementation(libs.room.runtime)
    implementation(libs.kuromoji.ipadic)
    ksp(libs.room.compiler)
    implementation(libs.room.ktx)

    implementation(libs.apache.lang3)

    implementation(libs.hilt)
    implementation(libs.jsoup)
    implementation(libs.re2j)
    ksp(libs.hilt.compiler)

    implementation(project(":innertube"))
    implementation(libs.innertubex)
    // Native QuickJS is quarantined to diagnostic builds while its security gate is open.
    add("debugImplementation", "io.github.dokar3:quickjs-kt-android:1.0.18-capsule-source-only")
    add("devReleaseImplementation", "io.github.dokar3:quickjs-kt-android:1.0.18-capsule-source-only")
    implementation(project(":lrclib"))
    implementation(project(":lastfm"))
    implementation(project(":betterlyrics"))
    implementation(project(":kizzy"))
    implementation("com.github.Kyant0:m3color:2025.4")
    implementation(libs.backdrop)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.websockets)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.server.content.negotiation)

    coreLibraryDesugaring(libs.desugaring)

    implementation(libs.timber)
    testImplementation(libs.junit)
    testImplementation("androidx.compose.ui:ui-test-junit4:${libs.versions.composeUi.get()}")
    debugImplementation("androidx.compose.ui:ui-test-manifest:${libs.versions.composeUi.get()}")
    // Android 17 regression coverage for the device LayoutNode/accessibility crash.
    testImplementation("org.robolectric:robolectric:4.18")
    testImplementation(libs.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    implementation("com.github.therealbush:translator:1.1.1")
    implementation("androidx.lifecycle:lifecycle-process:2.10.0")
    implementation("androidx.compose.material3.adaptive:adaptive:1.2.0")

    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        freeCompilerArgs.add("-Xannotation-default-target=param-property")
        freeCompilerArgs.add("-opt-in=kotlin.RequiresOptIn")
        suppressWarnings.set(true)
    }
}

// Surface the underlying assertion/Compose failure directly in CI logs.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
}
