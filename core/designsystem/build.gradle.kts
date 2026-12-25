plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.xinghou.core.designsystem"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// 本地离线缓存只有 profileinstaller 1.3.1 带 AAR；仅对单元测试配置对齐，避免离线解析失败。
configurations.matching { it.name.contains("UnitTest") }.configureEach {
    resolutionStrategy.force("androidx.profileinstaller:profileinstaller:1.3.1")
}

dependencies {
    implementation(project(":core:scene"))
    implementation(project(":core:model"))
    implementation(libs.androidx.activity.compose)
    // 仅用于把 lifecycle 族对齐到与 feature:weather 相同的 2.8.6（本地离线缓存版本），不调用其 API
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    api(libs.haze)
    testImplementation(libs.junit)
}