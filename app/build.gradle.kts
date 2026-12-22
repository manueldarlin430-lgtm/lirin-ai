plugins {
    alias(libs.plugins.android.application)
}

// LIRIN AI v1.1 ultracompatible y segura para instalar:
// minSdk 21, targetSdk 28, firma v1+v2 explicita, icono PNG normal,
// tema de plataforma simple, release no debuggable, solo permiso
// INTERNET y arranque local sin login ni claves.
// El workflow compila solo MainActivity (modo local); el resto del codigo
// original queda en el repo para reactivarlo cuando haya claves reales.
android {
    namespace = "com.example"
    compileSdk { version = release(37) { minorApiLevel = 0 } }

    defaultConfig {
        applicationId = "com.aistudio.lirinai.qvxmpk"
        minSdk = 21
        targetSdk = 28
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    lint {
        // targetSdk 28 es intencional para compatibilidad de instalacion.
        disable += "ExpiredTargetSdkVersion"
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
}
