import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties
import com.android.build.api.variant.ResValue
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
}


/** Mozilla Android EN-RU 2.1 artifacts. The build never trusts unpinned model bytes.
 * Generated assets are outside Git, downloaded at build time, not on the phone.
 */
abstract class PrepareBergamotAssets : DefaultTask() {
    @get:Input abstract val records: ListProperty<String>
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun prepare() {
        val directory = outputDirectory.get().asFile.resolve("bergamot/enru-2.1")
        directory.mkdirs()
        fun sha256(file: java.io.File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
        }
        for (record in records.get()) {
            val (name, sizeText, expected, location) = record.split('|')
            val size = sizeText.toLong()
            val file = directory.resolve(name)
            if (file.isFile && file.length() == size && sha256(file) == expected) continue
            val temporary = directory.resolve("$name.part")
            var success = false
            var lastFailure: Exception? = null
            repeat(3) {
                if (!success) {
                    val connection = URI("https://firefox-settings-attachments.cdn.mozilla.net/$location")
                        .toURL().openConnection() as HttpURLConnection
                    try {
                        connection.connectTimeout = 15_000
                        connection.readTimeout = 30_000
                        connection.instanceFollowRedirects = false
                        connection.setRequestProperty("Accept-Encoding", "identity")
                        check(connection.responseCode == 200) { "Mozilla model HTTP ${connection.responseCode}: $name" }
                        connection.inputStream.buffered().use { input ->
                            temporary.outputStream().buffered().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var written = 0L
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    written += n
                                    check(written <= size) { "Oversized Mozilla artifact: $name" }
                                    output.write(buffer, 0, n)
                                }
                                check(written == size) { "Incomplete Mozilla artifact: $name" }
                            }
                        }
                        check(sha256(temporary) == expected) { "Mozilla model SHA-256 mismatch: $name" }
                        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                        success = true
                    } catch (failure: Exception) {
                        lastFailure = failure
                        temporary.delete()
                    } finally {
                        connection.disconnect()
                    }
                }
            }
            check(success) { "Could not acquire pinned Bergamot artifact $name: ${lastFailure?.message}" }
        }
    }
}

val prepareBergamotAssets = tasks.register<PrepareBergamotAssets>("prepareBergamotAssets") {
    outputDirectory.set(layout.buildDirectory.dir("generated/capsuleBergamotAssets"))
    records.set(listOf(
        "model.enru.intgemm.alphas.bin|31561787|184cb5cda528eeefc0f75f5d0035d787b71d74af135e3c5608d01ae02ecfb920|main-workspace/translations-models/db6b48bb-b563-4ea1-bbf4-b033fa9cc482.bin",
        "vocab.enru.spm|904455|56ee63e14e8cb926c394242adc3ed7cc602644c3d33058cff2ce2959d52a6258|main-workspace/translations-models/568807dd-9620-4c4d-a0b5-d651d64c0ab0.spm",
        "lex.50.50.enru.s2t.bin|2774540|4d91839726b960e70b6d05c53d0cffd16262832b1c0e1ea99d66f412dcc6a239|main-workspace/translations-models/e88cc45c-0e0b-45d3-a957-8d1ba3a9b5aa.bin",
    ))
}

// Android supplies org.json. JSON-java has a different JSONException hierarchy;
// packaging it lets R8 produce code that ART rejects against the boot class.
configurations.configureEach {
    exclude(group = "org.json", module = "json")
}

tasks.register("verifyAndroidJsonRuntime") {
    doLast {
        val conflicts = configurations.getByName("universalReleaseRuntimeClasspath")
            .resolvedConfiguration.resolvedArtifacts.filter {
                it.moduleVersion.id.group == "org.json" && it.name == "json"
            }
        check(conflicts.isEmpty()) { "Desktop org.json must not enter the Android runtime: $conflicts" }
        logger.lifecycle("Android JSON runtime verified: platform org.json only")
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

        buildConfigField("String", "GIT_COMMIT", "\"$gitCommit\"")
        buildConfigField("String", "CAPSULE_RELEASE_PACKAGE", "\"$capsuleApplicationId\"")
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
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            isDebuggable = false
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("developmentRelease")
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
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
                "**/libdatastore_shared_counter.so"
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
        variant.sources.assets?.addGeneratedSourceDirectory(prepareBergamotAssets, PrepareBergamotAssets::outputDirectory)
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
    // Experimental local NMT (Maven Central, Apache-2.0 / bundled MPL-2.0 engine).
    implementation("com.duckduckgo.translatekit:translate-kit-android:0.4.2")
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
