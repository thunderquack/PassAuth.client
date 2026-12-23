pluginManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("../third_party/idscan-sdk/build/passauth-maven") }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("../third_party/idscan-sdk/build/passauth-maven") }
        exclusiveContent {
            forRepository {
                maven { url = uri("../third_party/idscan-sdk/vendor/maven") }
            }
            filter { includeModule("cz.adaptech.tesseract4android", "tesseract4android") }
        }
        ivy {
            url = uri("https://github.com/gmrtd/gmrtd/releases/download")
            patternLayout {
                artifact("v[revision]/[artifact].[ext]")
            }
            metadataSources { artifact() }
            content { includeModule("io.github.gmrtd", "gmrtd-android-16kb") }
        }
    }
}
rootProject.name = "PassAuthAndroid"
include(":app")
