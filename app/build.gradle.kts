plugins {
  alias(libs.plugins.android.application)
}

android {
  namespace = "com.frostysys"
  compileSdk { version = release(37) }

  defaultConfig {
    applicationId = "com.frostysys.chromeonsteroids"
    minSdk = 23
    targetSdk = 36
    versionCode = 24
    versionName = "0.20"

    vectorDrawables.useSupportLibrary = true
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  flavorDimensions += listOf("distribution", "engine")
  productFlavors {
    create("github") {
      isDefault = true
      dimension = "distribution"
      buildConfigField("boolean", "IS_FDROID", "false")
    }
    create("fdroid") {
      dimension = "distribution"
      buildConfigField("boolean", "IS_FDROID", "true")
    }
    create("gecko") {
      isDefault = true
      dimension = "engine"
      buildConfigField("boolean", "HAS_GECKOVIEW", "true")
      buildConfigField("String", "GECKOVIEW_VERSION", "\"162.0.20261214154921\"")
    }
    create("webview") {
      dimension = "engine"
      applicationId = "com.frostysys.chromeonsteroids2"
      buildConfigField("boolean", "HAS_GECKOVIEW", "false")
      buildConfigField("String", "GECKOVIEW_VERSION", "\"\"")
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      if (file(keystorePath).exists()) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    viewBinding = true
    buildConfig = true
  }

  testOptions { unitTests { isIncludeAndroidResources = true } }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }

  val enableGeckoAbiSplits =
    project.findProperty("enableGeckoAbiSplits")?.toString()?.toBoolean() == true
  if (enableGeckoAbiSplits) {
    splits {
      abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86_64")
        isUniversalApk = true
      }
    }
  }

  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
    resources {
      excludes += listOf(
        "META-INF/DEPENDENCIES",
        "META-INF/LICENSE*",
        "META-INF/NOTICE*",
        "META-INF/INDEX.LIST",
        "META-INF/*.kotlin_module"
      )
    }
  }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
  compilerOptions {
    freeCompilerArgs.add("-Xskip-metadata-version-check")
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.google.material)
  implementation(libs.androidx.constraintlayout)
  implementation(libs.androidx.recyclerview)
  implementation(libs.androidx.swiperefreshlayout)
  implementation(libs.androidx.activity.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.webkit)
  implementation(libs.okhttp)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  add("geckoImplementation", libs.geckoview)

  testImplementation(libs.junit)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
}
