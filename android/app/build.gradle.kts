import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.passauth.app"
    compileSdk = 37
    // Fetches from pinned upstream Git revision in docker/android-apk.Dockerfile.
    sourceSets {
        getByName("main") {
            java.srcDir("../../third_party/ultimateMRZ-SDK/java/android")
            jniLibs.srcDir("../../third_party/ultimateMRZ-SDK/binaries/android/jniLibs")
            assets.srcDir("../../third_party/ultimateMRZ-SDK/assets/models")
        }
    }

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

}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    implementation("io.github.gmrtd:gmrtd-android-16kb:1.12.0@aar")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.activity:activity:1.10.1")
    implementation("com.vanspring.idscan:idscan-ui-bundled:1.0.0-SNAPSHOT")
    implementation(platform("io.lightine.tessera:tessera-bom:1.2.1"))
    implementation("io.lightine.tessera:tessera-mrz-camera")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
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




