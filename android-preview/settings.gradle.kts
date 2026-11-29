pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://devrepo.kakao.com/nexus/content/groups/public/") {
            content {
                includeGroup("com.kakao.sdk")
                includeGroup("com.kakao.maps.open") // 카카오맵 SDK v2
            }
        }
    }
}
rootProject.name = "LastEatPreview"
include(":app")
