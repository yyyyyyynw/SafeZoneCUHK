import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// 從 local.properties（優先）或環境變數讀取 API Key，避免把 key 寫進版控。
// 需要的變數：MAPS_API_KEY、FIREBASE_*（見 README / local.properties.example）
val secretProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun secret(name: String): String =
    secretProperties.getProperty(name) ?: System.getenv(name) ?: ""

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

android {
    namespace = "com.example.safezonecuhk"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.safezonecuhk"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Google Maps API Key（AndroidManifest.xml 以 ${MAPS_API_KEY} 引用）
        manifestPlaceholders["MAPS_API_KEY"] = secret("MAPS_API_KEY")

        // 取代 google-services 插件原本由 google-services.json 產生的 Firebase 資源
        resValue("string", "google_app_id", secret("FIREBASE_APP_ID"))
        resValue("string", "gcm_defaultSenderId", secret("FIREBASE_SENDER_ID"))
        resValue("string", "google_api_key", secret("FIREBASE_API_KEY"))
        resValue("string", "project_id", secret("FIREBASE_PROJECT_ID"))
        resValue("string", "google_storage_bucket", secret("FIREBASE_STORAGE_BUCKET"))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Google Maps
    implementation("com.google.maps.android:maps-compose:4.3.3")
    implementation("com.google.android.gms:play-services-maps:18.2.0")
    implementation("com.google.android.gms:play-services-location:21.2.0")

    // Retrofit (網絡請求)
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    // *** 新增：日誌攔截器 (用於查看 500 錯誤的具體原? ***
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Google Auth
    implementation("com.google.android.gms:play-services-auth:21.0.0")

    // Coil (圖片加載)
    implementation("io.coil-kt:coil-compose:2.6.0")

    // Material Icons
    implementation("androidx.compose.material:material-icons-extended:1.6.3")

    // Firebase Messaging
    implementation("com.google.firebase:firebase-messaging:23.4.1")
}
