plugins {
    alias(libs.plugins.android.application)
}

android {
    buildToolsVersion = "37.0.0"
    namespace = "com.levelingtool.android"
    compileSdk {
        version = release(37)
    }

    bundle { language { enableSplit = false } }

    defaultConfig {
        applicationId = "com.levelingtool.android"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    testImplementation(libs.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.ext.junit)
}