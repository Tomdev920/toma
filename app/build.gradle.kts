import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.tomdev920.toma"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.tomdev920.toma"
        minSdk = 28
        targetSdk = 34
        versionCode = 83
        versionName = "3.62"
    }

    signingConfigs {
        create("release") {
            val ks = System.getenv("TOMA_KEYSTORE") ?: ""
            if (ks.isNotEmpty() && File(ks).exists()) {
                storeFile = File(ks)
                storePassword = System.getenv("TOMA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TOMA_KEY_ALIAS")
                keyPassword = System.getenv("TOMA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // R8 stays off: nothing here needs it and a broken release is worse than a big one.
            isMinifyEnabled = false
            isShrinkResources = false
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

    androidResources {
        noCompress += listOf("webp", "png", "ttf")
    }
}

// build stamp: 3.15 (36)

// build stamp: 3.16 (37)

// build stamp: 3.17 (38)

// build stamp: 3.18 (39)

// build stamp: 3.19 (40)

// build stamp: 3.20 (41)

// build stamp: 3.21 (42)

// build stamp: 3.22 (43)

// build stamp: 3.23 (44)

// build stamp: 3.24 (45)

// build stamp: 3.25 (46)

// build stamp: 3.26 (47)

// build stamp: 3.27 (48)

// build stamp: 3.28 (49)

// build stamp: 3.29 (50)

// build stamp: 3.30 (51)

// build stamp: 3.31 (52)

// build stamp: 3.32 (53)

// build stamp: 3.33 (54)

// build stamp: 3.34 (55)

// build stamp: 3.35 (56)

// build stamp: 3.36 (57)

// build stamp: 3.37 (58)

// build stamp: 3.38 (59)

// build stamp: 3.39 (60)

// build stamp: 3.40 (61)

// build stamp: 3.41 (62)

// build stamp: 3.42 (63)

// build stamp: 3.43 (64)

// build stamp: 3.44 (65)

// build stamp: 3.45 (66)

// build stamp: 3.46 (67)

// build stamp: 3.47 (68)

// build stamp: 3.48 (69)

// build stamp: 3.49 (70)

// build stamp: 3.50 (71)

// build stamp: 3.51 (72)

// build stamp: 3.52 (73)

// build stamp: 3.53 (74)

// build stamp: 3.54 (75)

// build stamp: 3.55 (76)

// build stamp: 3.56 (77)

// build stamp: 3.57 (78)

// build stamp: 3.58 (79) FINAL

// build stamp: 3.61 (82) — clip geometry logged, band slot no longer clips the figure

// build stamp: 3.62 (83) - defect fixes: alarms, mic, tts, images, crash screen, backup
