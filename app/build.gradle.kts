plugins {
    id("com.android.application")
}

android {
    namespace = "com.myapp.messages"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.myapp.messages"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    // Same key on every build, so new versions install over the old one
    signingConfigs {
        getByName("debug") {
            storeFile = file("fixed.keystore")
            storePassword = "android"
            keyAlias = "key"
            keyPassword = "android"
        }
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
