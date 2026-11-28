import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val localSettings = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val mapKey = localSettings.getProperty("KAKAO_MAP_NATIVE_KEY", "").trim().takeIf { it.matches(Regex("[a-fA-F0-9]{32}")) }.orEmpty()
val jsMapKey = localSettings.getProperty("KAKAO_MAP_JS_KEY", "").trim().takeIf { it.matches(Regex("[a-fA-F0-9]{32}")) }.orEmpty()
android {
    namespace = "com.lasteat.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.lasteat.preview"
        buildConfigField("String", "KAKAO_MAP_NATIVE_KEY", "\"$mapKey\"")
        buildConfigField("String", "KAKAO_MAP_JS_KEY", "\"$jsMapKey\"")
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0-preview"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}
dependencies {
    implementation("com.kakao.maps.open:android:2.15.2")
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
