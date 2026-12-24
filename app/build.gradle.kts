plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.dropclip"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.dropclip"
        minSdk = 29 // Android 10: lets us save to Downloads without a storage permission
        targetSdk = 34
        versionCode = 3
        versionName = "0.2.1"
        ndk {
            // Real phones only. Some budget phones still run 32-bit Android.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // The key is only on GitHub (as a secret) and in the owner's backup, never in this repository.
    val signingKey = System.getenv("SIGNING_KEY_FILE")
    if (signingKey != null) {
        signingConfigs.create("release") {
            storeFile = file(signingKey)
            storeType = "PKCS12"
            storePassword = System.getenv("SIGNING_PASSWORD")
            keyAlias = "dropclip"
            keyPassword = System.getenv("SIGNING_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    // yt-dlp and ffmpeg run as programs, so Android must unpack them on install.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    val engine = "0.18.1"
    implementation("io.github.junkfood02.youtubedl-android:library:$engine")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$engine")
}
