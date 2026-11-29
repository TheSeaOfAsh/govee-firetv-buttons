plugins {
    id("com.android.application")
}

// Release signing comes from the environment (GitHub Actions secrets); without it the release APK is unsigned.
val releaseKeystore: String? = System.getenv("HDMIBUTTONS_KEYSTORE")
// Optional local debug key, so your own rebuilds keep updating the copy already on your Fire TV.
val localDebugKeystore = rootProject.file("signing/debug.keystore")

android {
    namespace = "io.github.theseaofash.hdmibuttons"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.theseaofash.hdmibuttons"
        // Fire OS 8 = Android 11 (API 30). Fire OS 7 (Android 9) devices are not supported.
        minSdk = 30
        targetSdk = 30
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "1.0.0-dev"
    }

    signingConfigs {
        if (localDebugKeystore.exists()) {
            getByName("debug") {
                storeFile = localDebugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("HDMIBUTTONS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("HDMIBUTTONS_KEY_ALIAS") ?: "hdmibuttons"
                keyPassword = System.getenv("HDMIBUTTONS_KEY_PASSWORD") ?: System.getenv("HDMIBUTTONS_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        // Sideloaded app: targetSdk 30 on purpose (matches Fire OS 8), never published to an app store.
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Real org.json for unit tests (the Android one is a stub on the JVM).
    testImplementation("org.json:json:20240303")
}
