import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
  kotlin("jvm")
  id("org.jetbrains.compose") version "1.8.2"
  id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}

val windowsVariant: String = (project.findProperty("windowsVariant")?.toString() ?: "full").lowercase()
val hasJcef: Boolean = windowsVariant != "webview"
val appVersion = "0.18.0"
val appDisplayVersion = "0.18"
val appVersionCode = 22
val variantId = if (hasJcef) "windows-jcef-webview2" else "windows-webview2-only"
val packageNameStr = if (hasJcef) "Chrome on Steroids" else "Chrome on Steroids WebView"
val upgradeUuidStr = if (hasJcef) {
  "D3A5B2C1-4F7E-4B18-9E20-C05018000001"
} else {
  "D3A5B2C1-4F7E-4B18-9E20-C05018000002"
}

val generatedSrcDir = layout.buildDirectory.dir("generated/source/cosBuildInfo/kotlin")

val generateBuildInfo = tasks.register("generateCosBuildInfo") {
  inputs.property("versionName", appDisplayVersion)
  inputs.property("versionCode", appVersionCode)
  inputs.property("variantId", variantId)
  inputs.property("hasJcef", hasJcef)
  inputs.property("displayName", packageNameStr)
  outputs.dir(generatedSrcDir)
  doLast {
    val pkgDir = generatedSrcDir.get().asFile.resolve("com/frostysys/desktop")
    pkgDir.mkdirs()
    pkgDir.resolve("CosBuildInfo.kt").writeText(
      """
      package com.frostysys.desktop

      object CosBuildInfo {
          const val VERSION_NAME = "$appDisplayVersion"
          const val VERSION_CODE = $appVersionCode
          const val VARIANT_ID = "$variantId"
          const val HAS_JCEF = $hasJcef
          const val DISPLAY_NAME = "$packageNameStr"
      }
      """.trimIndent() + "\n"
    )
  }
}

sourceSets.named("main") {
  kotlin.srcDir(generatedSrcDir)
}

tasks.named("compileKotlin") {
  dependsOn(generateBuildInfo)
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  implementation(project(":shared"))
  implementation(compose.desktop.currentOs)
  implementation(compose.material3)
  implementation(compose.materialIconsExtended)
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
  // JNA for native Windows Registry WebView2 runtime detection and shell integration
  implementation("net.java.dev.jna:jna:5.17.0")
  implementation("net.java.dev.jna:jna-platform:5.17.0")

  if (hasJcef) {
    // Pre-compiled JCEF binaries (zero Chromium compilation from scratch)
    implementation("me.friwi:jcefmaven:135.0.20")
  }
}

compose.desktop {
  application {
    mainClass = "com.frostysys.desktop.MainKt"

    nativeDistributions {
      targetFormats(TargetFormat.Exe)
      packageName = packageNameStr
      packageVersion = appVersion
      description = if (hasJcef) {
        "Chrome on Steroids Desktop (Edge WebView2 + JCEF)"
      } else {
        "Chrome on Steroids Desktop (Edge WebView2 only)"
      }
      vendor = "frosty-sys"
      copyright = "Copyright (c) 2026 frosty-sys"
      licenseFile.set(rootProject.file("LICENSE"))

      modules(
        "java.desktop",
        "java.naming",
        "java.net.http",
        "java.logging",
        "java.sql",
        "java.management",
        "jdk.unsupported"
      )

      windows {
        menuGroup = "Chrome on Steroids"
        shortcut = true
        perUserInstall = true
        dirChooser = true
        upgradeUuid = upgradeUuidStr
      }
    }

    jvmArgs += listOf(
      "-Dfile.encoding=UTF-8",
      "-Dcos.variant=$variantId",
      "-Dcos.hasJcef=$hasJcef"
    )
  }
}
