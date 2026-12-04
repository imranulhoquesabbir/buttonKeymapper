plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.buttonremapper"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.buttonremapper"
        minSdk = 28
        targetSdk = 34
        // build number = GitHub Actions run number, so every push is a newer version
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = run
        versionName = "1.5.$run"
    }
    signingConfigs {
        // Fixed key => new APKs can update over the old one (no uninstall needed)
        create("fixed") {
            storeFile = file("release-key.p12")
            storeType = "pkcs12"
            storePassword = "android"
            keyAlias = "key0"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("fixed") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
