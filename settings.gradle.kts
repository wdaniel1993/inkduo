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
        // Onyx publishes only through its own Nexus; limit the repository to that group.
        maven {
            url = uri("https://repo.boox.com/repository/maven-public/")
            content { includeGroup("com.onyx.android.sdk") }
        }
    }
}

rootProject.name = "inkduo"
include(":app")
