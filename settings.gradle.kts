pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        maven {
            name = "MavenCentralMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        maven {
            name = "MavenCentralMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
        exclusiveContent {
            forRepository {
                maven {
                    url = uri("https://nexus-playground.pleos.ai/repository/maven-releases/")
                }
            }
            filter {
                includeGroupByRegex("ai\\.pleos.*")
            }
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "Way"
include(":app")
include(":auto")
include(":domain")
include(":data")
include(":data:device")
include(":data:phone")
include(":data:tmap")
include(":presentation")
include(":presentation:component")
include(":presentation:map")
include(":presentation:home")
include(":presentation:plan")
include(":presentation:drive")
