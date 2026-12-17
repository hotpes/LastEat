import java.net.URI
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val kakaoNativeAppKey = providers.gradleProperty("KAKAO_NATIVE_APP_KEY")
    .orElse(providers.environmentVariable("KAKAO_NATIVE_APP_KEY"))
    .getOrElse("")
    .trim()
require(kakaoNativeAppKey.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }) {
    "KAKAO_NATIVE_APP_KEY contains an invalid character."
}

val mapSettings = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun mapKey(name: String, fallback: String = "") = providers.gradleProperty(name)
    .orElse(providers.environmentVariable(name)).orNull?.trim()
    ?: mapSettings.getProperty(name, fallback).trim()

val customerApiRoot = mapKey("LAST_EAT_CUSTOMER_API_ROOT", "https://sway-tank-clear.ngrok-free.dev/api/v1")
val customerApiUri = URI(customerApiRoot)
require(customerApiUri.scheme == "https" && customerApiUri.host != null &&
    customerApiUri.userInfo == null && customerApiUri.rawQuery == null &&
    customerApiUri.rawFragment == null && customerApiUri.path.trimEnd('/') == "/api/v1"
) { "LAST_EAT_CUSTOMER_API_ROOT must be an HTTPS URL ending in /api/v1." }

android {
    namespace = "com.lasteat.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.lasteat.preview"
        for ((name, value) in mapOf(
            "KAKAO_MAP_NATIVE_KEY" to mapKey("KAKAO_MAP_NATIVE_KEY", kakaoNativeAppKey),
            "KAKAO_MAP_JS_KEY" to mapKey("KAKAO_MAP_JS_KEY")
        )) {
            require(value.isEmpty() || value.matches(Regex("[0-9a-fA-F]{32}"))) { "Invalid $name" }
            buildConfigField("String", name, "\"$value\"")
        }
        buildConfigField("String", "CUSTOMER_API_ROOT", "\"$customerApiRoot\"")
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0-preview"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        val kakaoRestKey = providers.gradleProperty("KAKAO_REST_API_KEY")
            .orElse(providers.environmentVariable("KAKAO_REST_API_KEY"))
            .getOrElse("").trim()
        require(kakaoRestKey.all { it.isLetterOrDigit() }) { "Invalid KAKAO_REST_API_KEY" }
        buildConfigField("String", "KAKAO_REST_API_KEY", "\"$kakaoRestKey\"")
        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoNativeAppKey\"")
        manifestPlaceholders["kakaoLoginScheme"] = if (kakaoNativeAppKey.isEmpty()) {
            "lasteat-kakao-unconfigured"
        } else {
            "kakao$kakaoNativeAppKey"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("com.google.code.gson:gson:2.11.0") // 저장 목록 기기 저장 (SavedLists.kt)
    implementation("com.kakao.maps.open:android:2.15.2")
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    implementation("com.kakao.sdk:v2-user:2.26.0")
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
