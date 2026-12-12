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
rootProject.name = "FervoTV"
include(":core", ":app-tv")

if (providers.gradleProperty("webviewPilot").isPresent) {
    include(":webview-pilot")
    project(":webview-pilot").projectDir = file("poc/webview")
}
