plugins {
    alias(libs.plugins.android.application)
}

// LIRIN AI v1.2 en linea y segura para instalar:
// minSdk 21, targetSdk 28, firma v1+v2 explicita, icono PNG normal,
// tema de plataforma simple, release no debuggable, solo permisos
// INTERNET y ACCESS_NETWORK_STATE. Chat IA gratis sin clave secreta
// (LLM7 anonimo + Pollinations) y busqueda DuckDuckGo/Wikipedia.
// El workflow compila solo MainActivity; el resto del codigo
// original queda en el repo.
android {
    namespace = "com.example"
    compileSdk { version = release(37) { minorApiLevel = 0 } }

    defaultConfig {
        applicationId = "com.aistudio.lirinai.qvxmpk"
        minSdk = 21
        targetSdk = 28
        versionCode = 3
        versionName = "1.2"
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
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }
}
