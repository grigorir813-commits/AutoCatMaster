plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "com.autocat.master"
 compileSdk = 36
 defaultConfig { applicationId = "com.autocat.master"; minSdk = 30; targetSdk = 36; versionCode = 1; versionName = "0.1" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
dependencies { implementation("com.google.mlkit:text-recognition:16.0.1") }
