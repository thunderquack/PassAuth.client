pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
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
includeBuild("../third_party/idscan-sdk") {
    dependencySubstitution {
        substitute(module("com.vanspring.idscan:idscan-ui-bundled")).using(project(":idscan-ui-bundled"))
        substitute(module("com.vanspring.idscan:idscan-core-android")).using(project(":idscan-core-android"))
        substitute(module("com.vanspring.idscan:idscan-core")).using(project(":idscan-core"))
    }
}
rootProject.name = "PassAuthAndroid"
include(":app")
