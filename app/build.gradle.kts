plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystore: String? = System.getenv("ANDROID_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.marcosbox.quattrino"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.marcosbox.quattrino"
        minSdk = 26
        targetSdk = 36
<<<<<<< HEAD
        versionCode = 19
        versionName = "0.14.0"
=======
        versionCode = 20
        versionName = "0.15.0"
>>>>>>> barra-scontrino
    }

    // La chiave di caricamento non sta nel repository: arriva dai segreti di GitHub.
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(bom)
    implementation("androidx.activity:activity-compose:1.10.1")
    // Blocco con impronta o volto. La versione di fragment va indicata: quella richiamata da biometric è troppo vecchia.
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.8")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    // Solo per chiedere il permesso di usare la cartella dell'app su Google Drive.
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    // Motore per la lettura degli scontrini sul telefono (il modello si scarica a parte, su richiesta).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
