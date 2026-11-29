pluginManagement {
  repositories {
    google()
    // hakuX DS: Maven Central read through Google's mirror of it first (the
    // same files): Maven Central answers GitHub's runners with 429 Too Many
    // Requests, which failed CI's downloads (#48); itself kept as the fallback
    maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
    mavenCentral()
    gradlePluginPortal()
  }
}
dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    // hakuX DS: Maven Central read through Google's mirror of it first (the
    // same files): Maven Central answers GitHub's runners with 429 Too Many
    // Requests, which failed CI's downloads (#48); itself kept as the fallback
    maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
    mavenCentral()
  }
}
rootProject.name = "hakuX"
include(":app")
