plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace = "de.crypto.overlay"; compileSdk = 35
 defaultConfig { applicationId = "de.crypto.overlay"; minSdk = 26; targetSdk = 28; versionCode = 1; versionName = "0.1" } }