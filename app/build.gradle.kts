plugins {
    id("com.android.application")
}

android {
    namespace = "com.george.w27wall"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.foldflow.app.beta"
        minSdk = 30          // TYPE_HINGE_ANGLE sensor appeared in Android 11
        targetSdk = 35
        versionCode = 160
        versionName = "12.8.10"
    }

    buildTypes {
        release {
            // сжатие кода и ресурсов — установочный файл заметно легче
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")

        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
