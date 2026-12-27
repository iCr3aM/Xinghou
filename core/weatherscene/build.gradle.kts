plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.xinghou.core.weatherscene"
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
        unitTests {
            isReturnDefaultValues = true
            all { test ->
                test.systemProperty("xinghou.module.dir", projectDir.absolutePath)
            }
        }
    }
}

// 离线环境：单测运行类路径沿用应用已缓存的 activity / lifecycle 版本，避免解析到未缓存 AAR。
configurations.configureEach {
    if (name.contains("UnitTest")) {
        resolutionStrategy {
            force(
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
    }
}

dependencies {
    implementation(project(":core:scene"))
    implementation(project(":core:model"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
