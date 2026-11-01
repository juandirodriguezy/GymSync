import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google.services)
}

// ─────────────────────────────────────────────────────────────────────
// Secretos del Agente de IA (OWASP MASVS-CRYPTO / CWE-798)
// Las credenciales de Retell AI se leen de local.properties (excluido de Git)
// o de variables de entorno del CI. Nunca se escriben en el código fuente.
// ─────────────────────────────────────────────────────────────────────
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        FileInputStream(file).use { load(it) }
    }
}

fun secret(name: String, fallback: String): String =
    localProperties.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }
        ?: fallback

val retellApiKey = secret("RETELL_API_KEY", "key_placeholder")
val retellAgentId = secret("RETELL_AGENT_ID", "agent_placeholder")

android {
    namespace = "com.example.myapplication"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.myapplication"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Credenciales inyectadas en tiempo de compilación (ver bloque superior)
        buildConfigField("String", "RETELL_API_KEY", "\"$retellApiKey\"")
        buildConfigField("String", "RETELL_AGENT_ID", "\"$retellAgentId\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.okhttp)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.googleid)
    implementation(libs.material)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation("androidx.webkit:webkit:1.17.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    // Recordatorios de clases en segundo plano (persisten tras reinicios)
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    // Skeletons animados (efecto shimmer) durante la carga de datos
    implementation("com.facebook.shimmer:shimmer:0.5.0")
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}

// Forzar googleid 1.1.1 — versiones posteriores requieren Kotlin 2.4+
configurations.all {
    resolutionStrategy {
        force("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    }
}