import java.util.Properties

plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
}

val envProperties = Properties().apply {
  listOf(".env.example", ".env").forEach { fileName ->
    val f = rootProject.file(fileName)
    if (f.exists()) {
      f.readLines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
          val idx = trimmed.indexOf('=')
          val key = trimmed.substring(0, idx).trim()
          val value = trimmed.substring(idx + 1).trim().trim('"')
          if (key.isNotEmpty()) {
            setProperty(key, value)
          }
        }
      }
    }
  }
}

fun envValue(key: String, default: String = ""): String {
  val raw = (System.getenv(key) ?: envProperties.getProperty(key, default)).trim()
  val upper = raw.uppercase()
  val isPlaceholder =
    raw.startsWith("your_", ignoreCase = true) ||
      raw.startsWith("<") ||
      upper.contains("YOUR_PROJECT_REF") ||
      upper.contains("PLACEHOLDER") ||
      upper.contains("REPLACE_ME") ||
      upper.contains("CHANGE_ME")
  return if (isPlaceholder) "" else raw.replace("\"", "\\\"")
}

android {
  namespace = "com.kuneplay.app.core"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    minSdk = 26

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    consumerProguardFiles("consumer-rules.pro")

    buildConfigField("String", "SUBDL_API_KEY", "\"${envValue("SUBDL_API_KEY")}\"")
    buildConfigField("String", "TRAKT_CLIENT_ID", "\"${envValue("TRAKT_CLIENT_ID")}\"")
    buildConfigField("String", "TRAKT_CLIENT_SECRET", "\"${envValue("TRAKT_CLIENT_SECRET")}\"")
    buildConfigField("String", "SIMKL_CLIENT_ID", "\"${envValue("SIMKL_CLIENT_ID")}\"")
    buildConfigField("String", "TMDB_API_KEY", "\"${envValue("TMDB_API_KEY")}\"")
    buildConfigField("String", "FREEKZ_KEY_TOKEN", "\"${envValue("FREEKZ_KEY_TOKEN")}\"")
    buildConfigField("String", "SUPABASE_URL", "\"${envValue("SUPABASE_URL")}\"")
    buildConfigField("String", "SUPABASE_ANON_KEY", "\"${envValue("SUPABASE_ANON_KEY")}\"")
    buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${envValue("GOOGLE_WEB_CLIENT_ID")}\"")
    buildConfigField("String", "GIFT_RECEIPT_PUBLIC_KEY", "\"${envValue("GIFT_RECEIPT_PUBLIC_KEY")}\"")
    buildConfigField("String", "GIFT_WORKER_BASE_URL", "\"${envValue("GIFT_WORKER_BASE_URL", "")}\"")
    buildConfigField("String", "FEEDBACK_WORKER_BASE_URL", "\"${envValue("FEEDBACK_WORKER_BASE_URL", "")}\"")
    buildConfigField("String", "TMDB_PROXY_BASE_URL", "\"${envValue("TMDB_PROXY_BASE_URL", "")}\"")
    buildConfigField("String", "STATIC_CATALOG_BASE_URL", "\"${envValue("STATIC_CATALOG_BASE_URL", "")}\"")
    buildConfigField("String", "TRAKT_REDIRECT_URI", "\"${envValue("TRAKT_REDIRECT_URI", "")}\"")
    buildConfigField("String", "DEFAULT_PLUGIN_REPO_URL", "\"${envValue("DEFAULT_PLUGIN_REPO_URL", "")}\"")
    buildConfigField("String", "APP_UPDATE_OWNER", "\"${envValue("APP_UPDATE_OWNER", "")}\"")
    buildConfigField("String", "APP_UPDATE_REPO", "\"${envValue("APP_UPDATE_REPO", "")}\"")
    buildConfigField("boolean", "APP_UPDATE_AUTO_CHECK_ENABLED", (envValue("APP_UPDATE_AUTO_CHECK_ENABLED", "false").trim().lowercase() == "true").toString())
    buildConfigField("boolean", "IS_SIDELOAD_BUILD", (envValue("IS_SIDELOAD_BUILD", "true").trim().lowercase() == "true").toString())
  }

  buildFeatures {
    buildConfig = true
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  testOptions {
    unitTests.isReturnDefaultValues = true
    unitTests.all {
      it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(2)
    }
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    freeCompilerArgs.addAll("-Xskip-metadata-version-check")
  }
}

dependencies {
  api(files("libs/quickjs-kt.jar"))
  // Missing private binary from GitHub import; stubbed in src/main/java/com/nuvio/engine/NuvioEngineStub.kt
  // compileOnly(files("libs/lib-nuvio-engine-android-0.1.6.aar"))
  // testImplementation(files("libs/lib-nuvio-engine-android-0.1.6.aar"))

  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.okhttp)
  implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.12.0")
  implementation(libs.logging.interceptor)
  implementation(libs.jsoup)
  implementation(libs.retrofit)
  implementation(libs.converter.moshi)
  implementation(libs.moshi.kotlin)
  ksp(libs.moshi.kotlin.codegen)
  implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.16.1")
  implementation("com.google.android.material:material:1.12.0")
  implementation("com.dylibso.chicory:runtime:1.0.0")

  compileOnly(platform(libs.androidx.compose.bom))
  compileOnly("androidx.compose.runtime:runtime")
  compileOnly("androidx.compose.ui:ui-graphics")

  testImplementation(libs.junit)
}
