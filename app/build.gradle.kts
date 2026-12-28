plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.abscomputer.uronto"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.abscomputer.uronto"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "0.1.3"
    }

    // v0.1: release build is signed with the debug key so CI produces an
    // installable APK immediately. Before public release, create a real
    // keystore, store it in GitHub Secrets and switch signingConfig here.
    // See README-BN.md ("Signing").
    signingConfigs {
        getByName("debug") {
            // default debug keystore
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        buildConfig = true // version name/code shown in the app + update check
    }

    compileOptions {
        // WireGuard tunnel library needs Java 8+ API desugaring.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    // No Material Components widgets are used; theme is AppCompat-based.
    // EncryptedSharedPreferences for the login token.
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Official WireGuard embeddable tunnel library (GoBackend).
    implementation("com.wireguard.android:tunnel:1.0.20260102")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}
