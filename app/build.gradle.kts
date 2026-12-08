plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.hideapps"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.hideapps"
        minSdk = 24
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
    }
    // Kunci tetap: semua build (termasuk dari GitHub) memakai tanda tangan yang sama,
    // sehingga versi baru bisa langsung menimpa versi lama.
    signingConfigs {
        create("tetap") {
            storeFile = file("launcher-aman.jks")
            storePassword = "launcheraman"
            keyAlias = "launcheraman"
            keyPassword = "launcheraman"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("tetap") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("tetap")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
