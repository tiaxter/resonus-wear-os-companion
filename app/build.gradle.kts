plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.juananzzz.resonus.wear"
    compileSdk = 36

    defaultConfig {
        // MUST be the phone app's applicationId: the Data Layer only connects
        // the two halves of one app. Build Resonus yourself with the same key.
        applicationId = "com.juananzzz.resonus"
        minSdk = 30 // Wear OS 3
        targetSdk = 34 // Wear OS 5 (Android 14)
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        // The release key has to be the one that signs your Resonus build.
        // Pass it from the environment so it never sits in the repo.
        create("release") {
            val store = System.getenv("RESONUS_KEYSTORE")
            if (store != null) {
                storeFile = file(store)
                storePassword = System.getenv("RESONUS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RESONUS_KEY_ALIAS")
                keyPassword = System.getenv("RESONUS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("RESONUS_KEYSTORE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // For the Maestro flows (.maestro): the same app with a made-up music
        // server inside. Its own id, so it sits beside the real one and never
        // touches its login.
        create("e2e") {
            initWith(getByName("debug"))
            isDebuggable = false
            applicationIdSuffix = ".e2e"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.navigation)
    implementation(libs.wear.input)
    debugImplementation(libs.wear.compose.ui.tooling)
    "e2eImplementation"(libs.okhttp.mockwebserver)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.session)

    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
}
