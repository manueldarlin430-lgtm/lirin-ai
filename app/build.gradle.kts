plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// LIRIN AI v1.1 ultracompatible (receta que si instalo en BUSINESS AI v1.3):
// minSdk 21, targetSdk 28, firma v1+v2 explicita, icono PNG normal,
// tema de plataforma simple y arranque local sin login ni claves.
// El workflow compila solo MainActivity (modo local); el resto del codigo
// original queda en el repo para reactivarlo cuando haya claves reales.
// Sin dependencias pesadas: APK pequeno y sin inicializaciones que tumben
// el instalador o la app al abrir.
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
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
}
