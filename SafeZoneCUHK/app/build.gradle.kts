import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// 從 local.properties（優先）或環境變數讀取設定，避免把 key 寫進版控。
// 需要的變數：MAPS_API_KEY、GOOGLE_WEB_CLIENT_ID、FIREBASE_*、BACKEND_BASE_URL
// （見 README / local.properties.example）
val secretProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun secret(name: String, default: String = ""): String =
    secretProperties.getProperty(name) ?: System.getenv(name) ?: default

val requiredSecrets = listOf(
    "MAPS_API_KEY",
    "FIREBASE_APP_ID",
    "FIREBASE_SENDER_ID",
    "FIREBASE_API_KEY",
    "FIREBASE_PROJECT_ID",
    "FIREBASE_STORAGE_BUCKET",
)
val missingSecrets = requiredSecrets.filter { secret(it).isEmpty() }
if (missingSecrets.isNotEmpty()) {
    logger.warn(
        "缺少 ${missingSecrets.joinToString()}：請在 local.properties 或環境變數中設定，" +
            "否則 Google Maps 與 FCM 推送將無法運作。"
    )
}

if (secret("GOOGLE_WEB_CLIENT_ID").isEmpty()) {
    logger.warn(
        "缺少 GOOGLE_WEB_CLIENT_ID：Google 登入將無法運作，" +
            "請填入與後端 GOOGLE_CLIENT_ID 相同的 Web Client ID。"
    )
}

// 後端網址：模擬器用 10.0.2.2 連到主機，實機請改成你電腦的區網 IP 或 HTTPS 網域。
val backendBaseUrl = secret("BACKEND_BASE_URL", "http://10.0.2.2:8000/")
    .trimEnd('/') + "/"
val googleWebClientId = secret("GOOGLE_WEB_CLIENT_ID")

android {
    namespace = "com.example.safezonecuhk"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.safezonecuhk"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Google Maps API Key（AndroidManifest.xml 以 ${MAPS_API_KEY} 引用）
        manifestPlaceholders["MAPS_API_KEY"] = secret("MAPS_API_KEY")

        // 取代 google-services 插件原本由 google-services.json 產生的 Firebase 資源
        resValue("string", "google_app_id", secret("FIREBASE_APP_ID"))
        resValue("string", "gcm_defaultSenderId", secret("FIREBASE_SENDER_ID"))
        resValue("string", "google_api_key", secret("FIREBASE_API_KEY"))
        resValue("string", "project_id", secret("FIREBASE_PROJECT_ID"))
        resValue("string", "google_storage_bucket", secret("FIREBASE_STORAGE_BUCKET"))

        buildConfigField("String", "BACKEND_BASE_URL", "\"$backendBaseUrl\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }

    buildTypes {
        debug {
            // 除錯時可把 RetrofitClient 的 log level 改成 BODY
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.security.crypto)

    // Google Maps / 定位 / Google 登入
    implementation(libs.maps.compose)
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)
    implementation(libs.play.services.auth)

    // 網路
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging.interceptor)

    // 圖片
    implementation(libs.coil.compose)

    // 推播
    implementation(libs.firebase.messaging)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
