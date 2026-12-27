pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("""androidx(\..*)?""")
                includeGroupByRegex("""com\.(android|google)(\..*)?""")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google {
            content {
                includeGroupByRegex("""androidx(\..*)?""")
                includeGroupByRegex("""com\.(android|google)(\..*)?""")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "grafema"

include(":app")
include(":baselineprofile")
include(":demo")
