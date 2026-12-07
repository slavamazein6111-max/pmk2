plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}
android {
    namespace = "ru.slvdev.pmk"
    compileSdk = 35
    defaultConfig {
        applicationId = "ru.slvdev.pmk.kt" // отдельное приложение, старое не затрёт
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }
    sourceSets["main"].manifest.srcFile("AndroidManifest.xml")
    sourceSets["main"].java.setSrcDirs(listOf("src"))
    sourceSets["main"].kotlin.setSrcDirs(listOf("src"))
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
}
