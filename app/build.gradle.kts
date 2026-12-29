plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.marcosbox.provascontrini"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.marcosbox.provascontrini"
        minSdk = 28
        targetSdk = 36
        versionCode = 3
        versionName = "prova 3"
        ndk { abiFilters += (project.findProperty("abi") as String? ?: "arm64-v8a,armeabi-v7a").split(",") }
    }
    // Chiave pubblica, solo per questa prova: serve a poter aggiornare l'app senza disinstallarla.
    signingConfigs { create("prova") { storeFile = file("prova.jks"); storePassword = "provaprova"; keyAlias = "prova"; keyPassword = "provaprova" } }
    // Non "debug": un'app in debug è più lenta e i tempi misurati sarebbero falsati. La chiave è quella di prova.
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("prova") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging { jniLibs { useLegacyPackaging = true } }
    lint { checkReleaseBuilds = false }
}
dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
}
