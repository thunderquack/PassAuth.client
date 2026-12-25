import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.passauth.app"
    compileSdk = 37
    val backendUrl = providers.environmentVariable("PASSAUTH_BACKEND_URL").orNull
        ?: error("PASSAUTH_BACKEND_URL is required. Set it in the local .env file.")
    require(backendUrl.startsWith("https://") && backendUrl.length > "https://".length) {
        "PASSAUTH_BACKEND_URL must be an HTTPS URL."
    }
    val normalizedBackendUrl = backendUrl.trimEnd('/')
    val diagnosticLogging = providers.environmentVariable("PASSAUTH_ENABLE_DIAGNOSTIC_LOGGING")
        .orElse("false").get().toBooleanStrictOrNull()
        ?: error("PASSAUTH_ENABLE_DIAGNOSTIC_LOGGING must be true or false.")
    val modernUi = providers.environmentVariable("PASSAUTH_ENABLE_MODERN_UI")
        .orElse("true").get().toBooleanStrictOrNull()
        ?: error("PASSAUTH_ENABLE_MODERN_UI must be true or false.")
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        buildConfigField("String", "PASSAUTH_BACKEND_URL", "\"$normalizedBackendUrl\"")
        buildConfigField("boolean", "ENABLE_DIAGNOSTIC_LOGGING", diagnosticLogging.toString())
        buildConfigField("boolean", "ENABLE_MODERN_UI", modernUi.toString())
        applicationId = "org.passauth.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    packaging {
        resources {
            excludes += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    implementation("org.jmrtd:jmrtd:0.8.11")
    implementation("net.sf.scuba:scuba-sc-android:0.0.27")
    implementation("io.github.michaldvorak-gemalto:jp2-android:1.1.0")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.activity:activity:1.10.1")
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("androidx.lifecycle:lifecycle-runtime:2.9.0")
}
