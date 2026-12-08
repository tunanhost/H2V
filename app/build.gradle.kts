plugins {
    id("com.android.application")
}

android {
    namespace = "com.example.verticaltextconverter"
    compileSdk = 34

    // 排除重复资源（解决cmap_info.txt冲突）
    packaging {
        resources {
            excludes += "com/itextpdf/text/pdf/fonts/cmap_info.txt"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/NOTICE.txt"
        }
    }

    defaultConfig {
        applicationId = "com.example.verticaltextconverter"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {
    // 安卓基础库
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")

    // PDF依赖（稳定版）
    implementation("com.itextpdf:itextpdf:5.5.13.3")
    implementation("com.itextpdf:itext-asian:5.2.0")
}