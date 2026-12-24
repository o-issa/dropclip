plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.mediasaver"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.mediasaver"
        minSdk = 29 // Android 10: lets us save to Downloads without a storage permission
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        ndk {
            // Real phones only. Some budget phones still run 32-bit Android.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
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
