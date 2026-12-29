plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.clientelitle.glowplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.clientelitle.glowplayer"
        minSdk = 22
        targetSdk = 28
        versionCode = 3
        versionName = "0.3.0"
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("GLOW_KEYSTORE_FILE") ?: "missing-release-key.jks")
            storePassword = System.getenv("GLOW_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("GLOW_KEY_ALIAS")
            keyPassword = System.getenv("GLOW_KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("com.google.android.exoplayer:exoplayer:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-hls:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-rtsp:2.19.1")
    implementation("com.google.android.exoplayer:exoplayer-ui:2.19.1")
    implementation("org.jellyfin.exoplayer:exoplayer-ffmpeg-extension:2.19.1+1")
}
