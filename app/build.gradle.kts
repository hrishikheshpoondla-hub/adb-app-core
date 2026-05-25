// ============================================================
// app/build.gradle.kts
// ============================================================
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.guardian.adbnavigator"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.guardian.adbnavigator"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        disable.add("PackagedPrivateKey")
    }
}

dependencies {
    // ADB over TCP (pure Kotlin, no native binary needed)
    // Add to settings.gradle.kts repositories: maven("https://jitpack.io")
    implementation("com.github.mobile-dev-inc:dadb:v1.2.10")

    // Core
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Permissions
    implementation("com.google.accompanist:accompanist-permissions:0.34.0")

    // AI models moved to pure Kotlin NLU implementation
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
    
    // Image loading
    implementation("io.coil-kt:coil-compose:2.6.0")
}

// settings.gradle.kts — add to dependencyResolutionManagement.repositories:
// maven { url = uri("https://jitpack.io") }
