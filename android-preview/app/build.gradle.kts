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

android {
    namespace = "com.lasteat.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.lasteat.preview"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0-preview"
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
    implementation("com.kakao.sdk:v2-user:2.26.0")
    implementation("com.kakao.maps.open:android:2.12.18") // 카카오맵 SDK v2 (같은 네이티브 앱 키 사용)
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
}