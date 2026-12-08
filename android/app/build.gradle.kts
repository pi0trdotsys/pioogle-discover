plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.pioogle.discover"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.pioogle.discover"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "0.1.4"
        // Adres Edge API (workers/api). Lokalnie: -PpioogleApi=http://10.0.2.2:8787
        val api = (project.findProperty("pioogleApi") as String?) ?: "https://pioogle-api.pioogle.workers.dev"
        buildConfigField("String", "API_BASE", "\"$api\"")
    }
    buildFeatures {
        aidl = true
        buildConfig = true
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
