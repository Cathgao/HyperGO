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
    }
}

rootProject.name = "HyperGO"
include(":app")
include(":cc-stubs")

// FlymeX is a submodule until it is published. Its build takes the place of the library of the same name.
require(file("flymex/settings.gradle.kts").isFile) { "FlymeX is missing. Run: git submodule update --init" }
// It looks for the SDK in a local.properties of its own.
file("local.properties").takeIf { it.isFile }?.copyTo(file("flymex/local.properties"), overwrite = true)
includeBuild("flymex")
