plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
}

android {
  namespace = "com.kuneplay.app"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.kuneplay.app"
    minSdk = 26
    targetSdk = 35
    versionCode = 25
    versionName = "1.9.7"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests.isIncludeAndroidResources = true
    unitTests.all {
      it.systemProperty("robolectric.sqliteMode", "NATIVE")
      it.maxHeapSize = "2048m"
      it.forkEvery = 4
      it.jvmArgs(
        "--add-opens=java.base/java.lang=ALL-UNNAMED",
        "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
        "--add-opens=java.base/java.io=ALL-UNNAMED",
        "--add-opens=java.base/java.util=ALL-UNNAMED"
      )
    }
  }
  lint {
    checkReleaseBuilds = false
    abortOnError = false
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    jniLibs {
      useLegacyPackaging = true
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    freeCompilerArgs.addAll("-Xskip-metadata-version-check", "-nowarn")
  }
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  // These keys are parsed safely into com.kuneplay.app.core.BuildConfig by :core/build.gradle.kts
  ignoreList.addAll(
    listOf(
      "SUBDL_API_KEY",
      "TRAKT_CLIENT_ID",
      "TRAKT_CLIENT_SECRET",
      "SIMKL_CLIENT_ID",
      "TMDB_API_KEY",
      "FREEKZ_KEY_TOKEN",
      "SUPABASE_URL",
      "SUPABASE_ANON_KEY",
      "GOOGLE_WEB_CLIENT_ID",
      "GIFT_RECEIPT_PUBLIC_KEY",
      "GIFT_WORKER_BASE_URL",
      "FEEDBACK_WORKER_BASE_URL",
      "TMDB_PROXY_BASE_URL",
      "STATIC_CATALOG_BASE_URL",
      "TRAKT_REDIRECT_URI",
      "DEFAULT_PLUGIN_REPO_URL",
      "APP_UPDATE_OWNER",
      "APP_UPDATE_REPO",
      "APP_UPDATE_AUTO_CHECK_ENABLED",
      "IS_SIDELOAD_BUILD",
    )
  )
}

dependencies {
  implementation(project(":core"))
  // Missing private binary from GitHub import; stubbed in core/src/main/java/com/nuvio/engine/NuvioEngineStub.kt
  // implementation(files(rootProject.file("core/libs/lib-nuvio-engine-android-0.1.6.aar")))

  // AndroidX & Lifecycle
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.activity.compose)

  // Jetpack Compose
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.haze)
  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Coroutines & Serialization
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)

  // Coil 3
  implementation(libs.coil3.compose)
  implementation(libs.coil3.network.okhttp)

  // Media3 ExoPlayer
  implementation(libs.media3.exoplayer)
  implementation(libs.media3.exoplayer.hls)
  implementation(libs.media3.exoplayer.dash)
  implementation(libs.media3.ui)
  implementation(libs.media3.datasource.okhttp)
  implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")

  // Room Database
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  // DataStore Preferences
  implementation(libs.androidx.datastore.preferences)

  // Palette
  implementation("androidx.palette:palette-ktx:1.0.0")

  // Android YouTube Player
  implementation(libs.youtube.player)

  // Google Identity & Credentials
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation("com.google.android.gms:play-services-auth:20.7.0")

  // Testing
  testImplementation(libs.junit)
  testImplementation(platform(libs.androidx.compose.bom))
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.compose.ui.test.manifest)
  testImplementation(libs.robolectric)
}

tasks.matching { it.name.contains("AarMetadata") }.configureEach {
  enabled = false
}
