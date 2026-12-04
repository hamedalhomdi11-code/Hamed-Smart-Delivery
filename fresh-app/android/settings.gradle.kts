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
rootProject.name = "HamedSmartDeliveryFresh"
include(":app", ":domain")
project(":app").projectDir = file("app")
project(":domain").projectDir = file("../domain")
