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
// TMAP 지도 SDK(TMap Vector Map SDK). 배포 조건을 확인하지 못해 저장소에 넣지 않고, tools/tmap/install_map_sdk.sh 로
// third_party/tmap 에 aar 두 개를 넣은 빌드만 :presentation:map-tmap 을 함께 빌드한다. 넣지 않은 빌드(CI 등)는 지금처럼 MapLibre 만 쓴다.
// way.tmapMapSdk=false 면 SDK 가 있어도 끈다. 값은 gradle/way-properties.gradle.kts 와 같이 -P, 환경 변수 WAY_TMAP_MAP_SDK,
// 저장소 맨 위 local.properties 순서로 찾고 비어 있으면 없는 것으로 본다.
val tmapSdkDir = File(settingsDir, "third_party/tmap")
val tmapMapSdkFlag: String? =
    providers.gradleProperty("way.tmapMapSdk")
        .orElse(providers.environmentVariable("WAY_TMAP_MAP_SDK"))
        .orElse(
            providers.fileContents(layout.rootDirectory.file("local.properties")).asText.map { text ->
                java.util.Properties().apply { load(text.reader()) }.getProperty("way.tmapMapSdk") ?: ""
            }
        )
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .orNull
val tmapMapSdk =
    File(tmapSdkDir, "tmap-sdk.aar").isFile && File(tmapSdkDir, "vsm-tmap-sdk.aar").isFile &&
        !tmapMapSdkFlag.equals("false", ignoreCase = true)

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
        if (tmapMapSdk) {
            // third_party/tmap 의 aar 를 com.skt.tmap 모듈로 읽는다. 라이브러리 모듈은 aar 파일을 바로 의존할 수 없어서(files(...)) 폴더 저장소로 둔다
            exclusiveContent {
                forRepository {
                    flatDir {
                        name = "TmapMapSdk"
                        dirs(tmapSdkDir)
                    }
                }
                filter {
                    includeGroup("com.skt.tmap")
                }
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
if (tmapMapSdk) {
    include(":presentation:map-tmap")
}
