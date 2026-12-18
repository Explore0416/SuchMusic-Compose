plugins {
    // AGP 9 内置 Kotlin（不再需要 org.jetbrains.kotlin.android，见 DEV-NOTES.md）
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.suchmusic.compose"

    // AGP 9 新语法；NexioUI 的 AAR 里 minCompileSdk=37.1，低于它会依赖校验直接失败
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.suchmusic.compose"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // P0 不混淆：NexioUI 大量内联/实验 API，先保构建稳定
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }

    testOptions {
        // android.jar 里的 org.json/Log 等是 stub；配合 testImplementation(org.json) 双保险
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.nexioui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)
}
