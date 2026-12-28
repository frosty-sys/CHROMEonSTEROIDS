plugins {
  kotlin("multiplatform")
}

kotlin {
  jvm("desktop") {
    compilerOptions {
      jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
  }

  sourceSets {
    commonMain.dependencies {
      // Zero mandatory external runtime deps so shared models/settings/updater logic
      // works identically on Android and Windows Compose Multiplatform.
    }
  }
}
