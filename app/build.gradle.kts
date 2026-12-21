plugins {
    id("com.android.application")
}

android {
    namespace = "dev.xyu.music"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.xyu.music"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resValue("string", "app_name", "XYU Music")
    }

    val keyPath = System.getenv("XYU_KEYSTORE_FILE")
    val signingPassword = System.getenv("XYU_KEYSTORE_PASSWORD")
    val stableSigning = if (!keyPath.isNullOrBlank() && !signingPassword.isNullOrBlank()) {
        signingConfigs.create("stable") {
            storeFile = file(keyPath)
            storePassword = signingPassword
            keyAlias = "xyu_music"
            keyPassword = signingPassword
        }
    } else null
    buildTypes {
        getByName("debug") {
            if (stableSigning != null) signingConfig = stableSigning
        }
        create("preview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            matchingFallbacks += listOf("debug")
            resValue("string", "app_name", "XYU Music 预览")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.activity:activity:1.10.1")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
