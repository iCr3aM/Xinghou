plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// 统一对齐 AndroidX 传递依赖版本到 libs.versions.toml 已声明版本，避免 releaseRuntimeClasspath
// 解析到未缓存旧版本（activity 1.8.2 / lifecycle 2.8.3 等），保证离线环境 debug/release 一致可构建。
subprojects {
    configurations.configureEach {
        resolutionStrategy {
            force(
                "androidx.profileinstaller:profileinstaller:1.3.1",
                "androidx.activity:activity:1.9.2",
                "androidx.activity:activity-ktx:1.9.2",
                "androidx.activity:activity-compose:1.9.2",
                "androidx.lifecycle:lifecycle-viewmodel-android:2.8.6",
                "androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6",
                "androidx.lifecycle:lifecycle-viewmodel-savedstate:2.8.6",
                "androidx.lifecycle:lifecycle-process:2.8.6",
                "androidx.lifecycle:lifecycle-livedata-core:2.8.6",
                "androidx.lifecycle:lifecycle-runtime-android:2.8.6",
                "androidx.collection:collection:1.4.5",
                "androidx.collection:collection-ktx:1.4.5",
            )
        }
    }
    // 离线环境无 lint-gradle 31.7.3 缓存；仅离线 release 构建跳过 lint/注解提取链路，
    // 在线构建与全量 verify_all（debug）保持原有 lint 行为不变。
    if (gradle.startParameter.isOffline) {
        tasks.configureEach {
            val offlineReleaseAux = name.contains("Release") &&
                (name.contains("Lint") || name.startsWith("lint") ||
                    name.startsWith("extractReleaseAnnotations") || name == "syncReleaseLibJars")
            if (offlineReleaseAux || name.startsWith("prepareLintJar") || name.contains("LocalLintAar")) {
                enabled = false
            }
        }
    }
}
