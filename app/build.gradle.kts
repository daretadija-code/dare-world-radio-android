// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Single source of truth for unified Windows + Android versioning (version.json)
val versionJsonFile = rootProject.file("version.json")
check(versionJsonFile.exists()) { "Missing central version.json at ${versionJsonFile.absolutePath}" }
val versionJsonText = versionJsonFile.readText(Charsets.UTF_8)
val sharedVersionName = Regex(""""version"\s*:\s*"([^"]+)"""").find(versionJsonText)?.groupValues?.get(1)
    ?: error("Missing 'version' in version.json")
val sharedVersionCode = Regex(""""androidVersionCode"\s*:\s*(\d+)""").find(versionJsonText)?.groupValues?.get(1)?.toInt()
    ?: error("Missing 'androidVersionCode' in version.json")
val sharedMinSdk = Regex(""""minAndroidSdk"\s*:\s*(\d+)""").find(versionJsonText)?.groupValues?.get(1)?.toInt()
    ?: 26
val sharedTargetSdk = Regex(""""targetAndroidSdk"\s*:\s*(\d+)""").find(versionJsonText)?.groupValues?.get(1)?.toInt()
    ?: 35
val sharedAppId = Regex(""""androidApplicationId"\s*:\s*"([^"]+)"""").find(versionJsonText)?.groupValues?.get(1)
    ?: "com.dareworldradio.android"

val releaseKeystorePath: String? = System.getenv("DWR_KEYSTORE_PATH")
val releaseKeystorePassword: String? = System.getenv("DWR_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = System.getenv("DWR_KEY_ALIAS")
val releaseKeyPassword: String? = System.getenv("DWR_KEY_PASSWORD")
val hasReleaseSigning: Boolean = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    File(releaseKeystorePath).exists()

android {
    namespace = "com.dareworldradio.android"
    compileSdk = 35

    defaultConfig {
        applicationId = sharedAppId
        minSdk = sharedMinSdk
        targetSdk = sharedTargetSdk
        // Loaded directly from central version.json (MAJOR*10000 + MINOR*100 + PATCH: 2.7.0 -> 20700)
        versionCode = sharedVersionCode
        versionName = sharedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = File(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        noCompress += listOf("bin", "gz", "db")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Core, SplashScreen & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    // Jetpack Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // AndroidX Media3 (ExoPlayer + HLS + MediaSession)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)

    // Station logos / favicons
    implementation(libs.coil.compose)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    // Unit testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)

    // Instrumented UI, launch & TalkBack semantics testing
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    // Debug tooling
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
