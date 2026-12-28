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
    if (providers.gradleProperty("enableDesktopKmp").orNull?.toBoolean() == true) {
      maven {
        url = uri("https://maven.pkg.jetbrains.space/public/p/compose/dev")
        content { includeGroupByRegex("org\\.jetbrains\\.(compose|skiko).*") }
      }
    }
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

val enableDesktopKmpFlag =
  providers.gradleProperty("enableDesktopKmp").orNull?.toBoolean() == true

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    if (enableDesktopKmpFlag) {
      maven {
        url = uri("https://maven.pkg.jetbrains.space/public/p/compose/dev")
        content { includeGroupByRegex("org\\.jetbrains\\.(compose|skiko).*") }
      }
    }
    maven {
      url = uri("https://maven.mozilla.org/maven2/")
      content { includeGroup("org.mozilla.geckoview") }
    }
  }
}

rootProject.name = "Chrome on Steroids"

include(":app")

val enableDesktopKmp =
  providers.gradleProperty("enableDesktopKmp").orNull?.toBoolean() == true
if (enableDesktopKmp) {
  include(":shared")
  include(":desktopApp")
}
