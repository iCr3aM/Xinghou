plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.xinghou.feature.weather"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            all { test ->
                test.systemProperty("xinghou.module.dir", projectDir.absolutePath)
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// 本地离线缓存只有 profileinstaller 1.3.1 带 AAR；仅对单元测试配置对齐，避免离线解析失败。
configurations.matching { it.name.contains("UnitTest") }.configureEach {
    resolutionStrategy.force(
        "androidx.profileinstaller:profileinstaller:1.3.1",
        "androidx.activity:activity:1.9.2",
        "androidx.activity:activity-ktx:1.9.2",
        "androidx.activity:activity-compose:1.9.2",
        "androidx.lifecycle:lifecycle-viewmodel-android:2.8.6",
        "androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6",
        "androidx.lifecycle:lifecycle-viewmodel-savedstate:2.8.6",
        "androidx.lifecycle:lifecycle-process:2.8.6",
        "androidx.lifecycle:lifecycle-livedata-core:2.8.6",
        "androidx.collection:collection:1.4.5",
        "androidx.collection:collection-ktx:1.4.5",
    )
}

dependencies {
    implementation(project(":core:scene"))
    implementation(project(":core:weatherscene"))
    implementation(project(":core:model"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
