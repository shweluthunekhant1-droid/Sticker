pluginManagement {
    repositories {
        // Google-hosted Maven Central mirror reduces transient 429 failures
        // from shared GitHub Actions egress IPs.
        maven {
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Keep the mirror first; official repositories remain as fallbacks.
        maven {
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "FREEPIX-Sticker-Studio"
include(":app")
