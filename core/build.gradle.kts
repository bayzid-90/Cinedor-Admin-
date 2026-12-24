// The phone app's server code (a copy: see tools/sync.sh), used by the Quality page to list a title's links.
plugins { alias(libs.plugins.android.library) }

android {
  namespace = "com.example.core"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  defaultConfig {
    minSdk = 24
    // The servers used here need no key.
    buildConfigField("String", "CINEPULSE_API_KEY", "\"\"")
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures { buildConfig = true }
}

dependencies {
  api(libs.androidx.core.ktx)
  api(libs.kotlinx.coroutines.android)
  api(libs.kotlinx.coroutines.core)
  api(libs.okhttp)
  // The version the app's picture library already brings.
  api("com.squareup.okio:okio:3.9.0")
}
