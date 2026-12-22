import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
    id("com.google.dagger.hilt.android")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val geminiApiKey = localProps.getProperty("GEMINI_API_KEY", "")

android {
    namespace = "com.snapmind.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.snapmind.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"

        buildConfigField("String", "GEMINI_API_KEY", "\"$geminiApiKey\"")
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    flavorDimensions += "mode"
    productFlavors {
        create("lite") {
            dimension = "mode"
            applicationIdSuffix = ".lite"
            versionNameSuffix = "-lite"
            buildConfigField("boolean", "REQUIRES_ONLINE_RESOURCE_DOWNLOAD", "true")
            resValue("string", "app_name", "SnapMind Lite")
        }
        create("offline") {
            dimension = "mode"
            applicationIdSuffix = ".offline"
            versionNameSuffix = "-offline"
            buildConfigField("boolean", "REQUIRES_ONLINE_RESOURCE_DOWNLOAD", "false")
            resValue("string", "app_name", "SnapMind Offline")
        }
    }

    signingConfigs {
        create("release") {
            val ks = rootProject.file("release.keystore")
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "snapmind123"
                keyAlias = System.getenv("KEY_ALIAS") ?: "snapmind"
                keyPassword = System.getenv("KEY_PASSWORD") ?: "snapmind123"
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
            val ks = rootProject.file("release.keystore")
            if (ks.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Compose + Material 3 + Core Icons only (saves ~18 MB vs material-icons-extended)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.navigation:navigation-compose:2.8.4")

    // Hilt DI + Hilt Navigation + Hilt WorkManager
    implementation("com.google.dagger:hilt-android:2.52")
    kapt("com.google.dagger:hilt-android-compiler:2.52")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    implementation("androidx.hilt:hilt-work:1.2.0")
    kapt("androidx.hilt:hilt-compiler:1.2.0")

    // Room + FTS4
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    kapt("androidx.room:room-compiler:$roomVersion")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Coroutines & Play Services Tasks
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Coil
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Lite flavor: Play Services dynamic Latin + Hindi (Devanagari) OCR (~400 KB total in APK)
    "liteImplementation"("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    "liteImplementation"("com.google.android.gms:play-services-mlkit-text-recognition-devanagari:16.0.1")

    // Offline flavor: Bundled on-device Latin + Hindi (Devanagari) OCR (zero internet permission)
    "offlineImplementation"("com.google.mlkit:text-recognition:16.0.1")
    "offlineImplementation"("com.google.mlkit:text-recognition-devanagari:16.0.1")
}
