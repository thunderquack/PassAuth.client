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
includeBuild("../idscan-sdk")
rootProject.name = "PassAuthAndroid"
include(":app")
