plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.vikgpt.currencyir"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vikgpt.currencyir"
        minSdk = 23
        targetSdk = 28
        versionCode = 12
        versionName = "0.1.31"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
