plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace = "de.crypto.overlay"; compileSdk = 35
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 defaultConfig { applicationId = "de.crypto.overlay"; minSdk = 26; targetSdk = 28; versionCode = 1; versionName = "0.1" } }
dependencies { implementation("com.squareup.okhttp3:okhttp:4.12.0") }