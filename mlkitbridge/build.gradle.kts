plugins {
    alias(libs.plugins.android.application)
}
android {
    namespace = "dev.capsule.translation"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    val capsulePackage = providers.gradleProperty("capsuleApplicationId").get()
    defaultConfig {
        applicationId = capsulePackage + ".translator"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1-experimental"
        manifestPlaceholders["capsuleClientPackage"] = capsulePackage
    }
    signingConfigs {
        create("developmentRelease") {
            val key = rootProject.file("app/keystore/development-release.keystore")
            if (key.exists()) {
                storeFile = key
                storePassword = System.getenv("DEV_STORE_PASSWORD")
                keyAlias = System.getenv("DEV_KEY_ALIAS")
                keyPassword = System.getenv("DEV_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release { isMinifyEnabled = false }
        create("devRelease") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            manifestPlaceholders["capsuleClientPackage"] = capsulePackage + ".dev"
            signingConfig = signingConfigs.getByName("developmentRelease")
        }
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["capsuleClientPackage"] = capsulePackage + ".debug"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
dependencies {
    implementation("com.google.mlkit:translate:17.0.3")
}
