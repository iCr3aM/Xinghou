plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.xinghou.core.data"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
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

// 离线单测环境只缓存了 profileinstaller 1.3.1 的 AAR，unit test 配置强制对齐该版本。
configurations.matching { it.name.contains("UnitTest") }.configureEach {
    resolutionStrategy.force("androidx.profileinstaller:profileinstaller:1.3.1")
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:domain"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
