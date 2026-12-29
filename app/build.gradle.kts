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
        versionCode = 7
        versionName = "0.1.6"
    }

    // Permanent release signing (v0.1.4): the keystore lives in GitHub
    // Secrets (URONTO_KEYSTORE_B64 etc.), CI decodes it to a file and
    // passes its path + passwords via env. Every release then carries
    // the SAME signature, so updates install over the old version.
    // (Before this, CI signed with a fresh debug key per runner, so
    // Android refused updates: "The app wasn't installed".)
    // Without the env (local build) it falls back to the debug key.
    // See README-BN.md ("Signing").
    val releaseKeystore = System.getenv("URONTO_KEYSTORE_FILE")
    signingConfigs {
        getByName("debug") {
            // default debug keystore
        }
        if (!releaseKeystore.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("URONTO_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("URONTO_KEY_ALIAS") ?: "uronto"
                keyPassword = System.getenv("URONTO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = if (!releaseKeystore.isNullOrBlank())
                signingConfigs.getByName("release")
            else
                signingConfigs.getByName("debug")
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
