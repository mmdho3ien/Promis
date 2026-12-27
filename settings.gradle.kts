pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "Promise"

include(
    ":app",
    ":core:domain",
    ":core:data",
    ":core:designsystem",
    ":feature:today",
    ":feature:study",
    ":feature:projects",
    ":feature:routines",
    ":feature:progress",
)
