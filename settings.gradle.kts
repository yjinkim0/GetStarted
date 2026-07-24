pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // NAVER Map SDK (구버전 아티팩트를 참조하는 트랜지티브 의존성 대비용 레거시 저장소)
        maven { url = uri("https://repository.map.naver.com/archive/maven") }
    }
}

rootProject.name = "NaverCurrentLocation"
include(":app")
