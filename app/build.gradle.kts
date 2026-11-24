
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

// ==========================================
// 讀取 local.properties
// ==========================================

val localProperties = Properties().apply {

    val file = rootProject.file("local.properties")

    if (file.exists()) {
        file.inputStream().use {
            load(it)
        }
    }
}

// 將 API Key 轉換成 BuildConfig 可使用的字串
fun apiKeyField(name: String): String {

    val key = localProperties
        .getProperty(name, "")
        .trim()

    return "\"" +
            key.replace("\\", "\\\\")
                .replace("\"", "\\\"") +
            "\""
}

// ==========================================
// Android 設定
// ==========================================

android {

    namespace = "com.example.ai_foodcoach"

    compileSdk = 36

    defaultConfig {

        applicationId = "com.example.ai_foodcoach"

        minSdk = 26
        targetSdk = 35

        versionCode = 1
        versionName = "1.0"

        // Gemini API Key
        buildConfigField(
            "String",
            "GEMINI_API_KEY",
            apiKeyField("GEMINI_API_KEY")
        )

        // Roboflow API Key
        buildConfigField(
            "String",
            "ROBOFLOW_API_KEY",
            apiKeyField("ROBOFLOW_API_KEY")
        )
    }

    // 開啟 ViewBinding 與 BuildConfig
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    // Java 17
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Kotlin 17
    kotlinOptions {
        jvmTarget = "17"
    }
}

// ==========================================
// 專案依賴
// ==========================================

dependencies {

    // Android 基本套件
    implementation(
        "androidx.core:core-ktx:1.13.1"
    )

    implementation(
        "androidx.appcompat:appcompat:1.7.0"
    )

    implementation(
        "com.google.android.material:material:1.12.0"
    )

    // DrawerLayout
    implementation(
        "androidx.drawerlayout:drawerlayout:1.2.0"
    )

    // RecyclerView
    implementation(
        "androidx.recyclerview:recyclerview:1.3.2"
    )

    // Gson JSON 處理
    implementation(
        "com.google.code.gson:gson:2.10.1"
    )

    // DataStore
    implementation(
        "androidx.datastore:datastore-preferences:1.1.1"
    )

    // Kotlin Coroutines
    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1"
    )

    // Lifecycle
    implementation(
        "androidx.lifecycle:lifecycle-runtime-ktx:2.8.7"
    )

    // ==========================================
    // CameraX
    // ==========================================

    val cameraxVersion = "1.6.1"

    implementation(
        "androidx.camera:camera-core:$cameraxVersion"
    )

    implementation(
        "androidx.camera:camera-camera2:$cameraxVersion"
    )

    implementation(
        "androidx.camera:camera-lifecycle:$cameraxVersion"
    )

    implementation(
        "androidx.camera:camera-view:$cameraxVersion"
    )

    // ==========================================
    // Health Connect
    // ==========================================

    implementation(
        "androidx.health.connect:connect-client:1.1.0"
    )

    // ==========================================
    // Retrofit
    // ==========================================

    implementation(
        "com.squareup.retrofit2:retrofit:2.11.0"
    )

    implementation(
        "com.squareup.retrofit2:converter-gson:2.11.0"
    )

    // ==========================================
    // OkHttp
    // ==========================================

    implementation(
        "com.squareup.okhttp3:logging-interceptor:4.12.0"
    )

    // ==========================================
    // Firebase
    // ==========================================

    // Firebase BoM
    implementation(
        platform(
            "com.google.firebase:firebase-bom:34.17.0"
        )
    )

    // Firebase AI Logic
    implementation(
        "com.google.firebase:firebase-ai"
    )

    // Firebase App Check 核心
    implementation(
        "com.google.firebase:firebase-appcheck"
    )

    // Debug 測試使用
    debugImplementation(
        "com.google.firebase:firebase-appcheck-debug"
    )

    // Play Integrity
    // 使用 implementation，
    // 避免 Debug 編譯時找不到 PlayIntegrityAppCheckProviderFactory
    implementation(
        "com.google.firebase:firebase-appcheck-playintegrity"
    )
}
