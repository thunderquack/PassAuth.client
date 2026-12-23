import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.passauth.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.passauth.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("io.github.gmrtd:gmrtd-android-16kb:1.12.0@aar")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("androidx.core:core:1.15.0")
}
val verifyGmrtd by tasks.registering {
    doLast {
        val aar = configurations.getByName("debugRuntimeClasspath")
            .resolvedConfiguration.resolvedArtifacts
            .first { it.moduleVersion.id.group == "io.github.gmrtd" &&
                     it.name == "gmrtd-android-16kb" }.file
        val expected = "10dd6a87445cecd02ae7355258eb1b43de7e76b6e3a0f550ff6ec1811ca07f3f"
        val actual = MessageDigest.getInstance("SHA-256")
            .digest(aar.readBytes()).joinToString("") { "%02x".format(it) }
        check(actual == expected) { "gmrtd AAR checksum mismatch: $actual" }
    }
}

tasks.named("preBuild") {
    dependsOn(verifyGmrtd)
}
