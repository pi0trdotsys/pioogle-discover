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
        versionCode = 18
        versionName = "0.10.0"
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
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.7.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
