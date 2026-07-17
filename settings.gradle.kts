pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://maven.citizensnpcs.co/repo") {
            name = "citizens-repo"
        }
    }
}

rootProject.name = "la-challenge-network"

include("challenge-plugin")
include("lobby-plugin")
include("pvp-plugin")
include("seed-validator-plugin")
include("velocity-plugin")
