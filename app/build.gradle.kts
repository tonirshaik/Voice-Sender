plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.piyal.voicesender"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.piyal.voicesender"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }

    val vsKeystore = System.getenv("VS_KEYSTORE")
    if (vsKeystore != null && file(vsKeystore).exists()) {
        signingConfigs {
            create("fixed") {
                storeFile = file(vsKeystore)
                storePassword = System.getenv("VS_PASS")
                keyAlias = "voicesender"
                keyPassword = System.getenv("VS_PASS")
            }
        }
        buildTypes {
            getByName("debug") {
                signingConfig = signingConfigs.getByName("fixed")
            }
        }
    }
}
