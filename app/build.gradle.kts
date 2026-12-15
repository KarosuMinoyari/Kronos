import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Version nur in version.properties pflegen; versionCode = MAJOR*10000 + MINOR*100 + PATCH steigt mit jeder Version.
val appVersion: String = Properties()
    .apply { rootProject.file("version.properties").inputStream().use { load(it) } }
    .getProperty("version")
val versionParts = appVersion.split(".").map(String::toInt)
check(versionParts.size == 3 && versionParts.all { it in 0..99 }) { "version.properties: MAJOR.MINOR.PATCH, je 0–99" }

android {
    namespace = "de.oscar.tagesplan"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.oscar.tagesplan"
        minSdk = 26
        targetSdk = 35
        versionCode = versionParts[0] * 10000 + versionParts[1] * 100 + versionParts[2]
        versionName = appVersion
        // Texterkennung bringt je Architektur eigene Bibliotheken mit: nur Handys (64 und 32 Bit), keine Emulatoren.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // Fester Debug-Schlüssel im Repo (kein Geheimnis): jede APK, lokal oder aus GitHub Actions,
    // hat dieselbe Signatur und lässt sich ohne Deinstallation drüberinstallieren.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.tesseract4android)
    // Eigene Aufnahme-Ansicht für die Nährwert-Schilder und den Bon (läuft lokal, nichts wird gespeichert).
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Android bringt org.json mit; in JVM-Unit-Tests ist es nur ein Stub, daher die echte Bibliothek (nur für Tests).
    testImplementation(libs.org.json)
}
