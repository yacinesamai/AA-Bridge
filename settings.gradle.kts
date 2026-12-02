pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "CarAALink"
include(":app")
include(":protocol")

include(":aare-aap")
project(":aare-aap").projectDir = file("aare-aap")
