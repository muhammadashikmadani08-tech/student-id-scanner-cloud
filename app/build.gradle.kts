import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    // Google services plugin: reads app/google-services.json and generates
    // the Firebase config (including default_web_client_id for Google
    // sign-in). The build FAILS without the real google-services.json —
    // see README-CLOUD.md. Do not remove this plugin.
    id("com.google.gms.google-services")
}

// FCM push webhook config (v1.16): the endpoint URL + shared secret
// come from local.properties (local builds) or from the GitHub Actions
// workflow step that writes local.properties from repo secrets (CI).
// Empty values mean "push disabled" — PushNotifier no-ops and scanning
// works exactly as before. The secret is NEVER committed:
// local.properties is gitignored; see local.properties.example.
val pushProps = Properties()
val pushPropsFile = rootProject.file("local.properties")
if (pushPropsFile.exists()) {
    pushPropsFile.inputStream().use { pushProps.load(it) }
}
fun pushProp(key: String): String =
    pushProps.getProperty(key, "").replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.institution.idscanner.cloud"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.institution.idscanner.cloud"
        minSdk = 24
        targetSdk = 34
        versionCode = 15
        versionName = "1.18"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Push endpoint config for PushNotifier (empty = disabled).
        buildConfigField("String", "FCM_PUSH_URL", "\"${pushProp("fcm.push.url")}\"")
        buildConfigField("String", "FCM_PUSH_SECRET", "\"${pushProp("fcm.push.secret")}\"")
        // Guardian-email verification endpoint (v1.18, GuardianVerifyClient).
        // Same shared secret as the push endpoint; empty = verification
        // calls fail with a setup message, saving still works.
        buildConfigField("String", "VERIFY_URL", "\"${pushProp("verify.url")}\"")
    }

    // Fixed debug keystore committed in keystore/debug.keystore so every
    // build (including GitHub Actions) signs with the SAME SHA-1. That
    // fingerprint must be registered in Firebase console for Google
    // sign-in (error code 10 = DEVELOPER_ERROR otherwise). This is a
    // DEBUG keystore with the standard public debug credentials — it is
    // safe to commit and must never be used for a release build.
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions { jvmTarget = "1.8" }
    // buildConfig = true: AGP 8 does not generate BuildConfig by
    // default; PushNotifier reads FCM_PUSH_URL / FCM_PUSH_SECRET
    // from it (see the buildConfigField lines in defaultConfig).
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")

    // CameraX
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.guava:guava:32.1.2-android")

    // ML Kit: barcode + text recognition (OCR)
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.mlkit:text-recognition:16.0.0")

    // Firebase (BOM 33.7.0 pins auth/firestore/storage to mutually
    // compatible versions). Firestore is the source of truth; Room and
    // DataStore are NOT used in this variant.
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-storage-ktx")

    // Google sign-in (classic GoogleSignInClient API)
    implementation("com.google.android.gms:play-services-auth:21.2.0")

    // Task.await() extensions for Firebase Task APIs
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Image loading for student photos (Storage URLs)
    implementation("io.coil-kt:coil-compose:2.7.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
