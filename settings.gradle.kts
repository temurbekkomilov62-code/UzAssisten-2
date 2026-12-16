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
    }
}
rootProject.name = "UzAssistent"
include(
    ":app", ":core", ":domain", ":data",
    ":feature-home", ":feature-chat", ":feature-discover", ":feature-library", ":feature-spaces", ":feature-settings",
)
