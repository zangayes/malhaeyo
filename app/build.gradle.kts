import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.malhaeyo.korean"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.malhaeyo.korean"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        // GitHub repo (owner/name) that hosts app releases, set in gradle.properties
        buildConfigField("String", "UPDATE_REPO", "\"${project.findProperty("malhaeyo.repo") ?: ""}\"")
    }

    signingConfigs {
        create("release") {
            // key and passwords live only on this PC (local.properties + app/malhaeyo-release.jks, both git-ignored)
            val local = Properties().apply {
                rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
            }
            storeFile = file("malhaeyo-release.jks")
            storePassword = local.getProperty("malhaeyo.storePassword", "")
            keyAlias = "malhaeyo"
            keyPassword = local.getProperty("malhaeyo.keyPassword", "")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
