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

rootProject.name = "Xinghou"
include(
    ":app",
    ":core:model",
    ":core:domain",
    ":core:data",
    ":core:scene",
    ":core:designsystem",
    ":feature:weather",
    ":feature:locations",
    ":feature:settings",
)