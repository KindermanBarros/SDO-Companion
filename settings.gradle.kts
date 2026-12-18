pluginManagement {
    includeBuild("build-logic")
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "SDOCompanion"
include(
    ":app",
    ":core:domain",
    ":core:designsystem",
    ":core:ui",
    ":core:data",
    ":feature:settings",
    ":feature:auth",
    ":feature:journal",
    ":feature:library",
    ":feature:session",
    ":feature:historian",
    ":feature:dashboard",
    ":feature:character",
)
