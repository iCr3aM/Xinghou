import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// 每次打包构建自动升级版本：VERSION_CODE +1，VERSION_NAME 末尾位 +1，并写回根目录 version.properties。
val versionFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionFile.isFile) versionFile.inputStream().use { load(it) }
}
val buildLikeTask = gradle.startParameter.taskNames.any { raw ->
    val task = raw.substringAfterLast(':').lowercase()
    task.startsWith("assemble") || task.startsWith("bundle") ||
        task.startsWith("install") || task.startsWith("package")
}
if (buildLikeTask) {
    val nextCode = (versionProps.getProperty("VERSION_CODE") ?: "1").toInt() + 1
    val parts = (versionProps.getProperty("VERSION_NAME") ?: "0.1.0")
        .split(".").map { it.toIntOrNull() ?: 0 }.toMutableList()
    while (parts.size < 3) parts.add(0)
    parts[parts.size - 1] = parts.last() + 1
    versionProps.setProperty("VERSION_CODE", nextCode.toString())
    versionProps.setProperty("VERSION_NAME", parts.joinToString("."))
    versionFile.outputStream().use { versionProps.store(it, "Auto-incremented on build") }
    logger.lifecycle("Xinghou version -> ${versionProps.getProperty("VERSION_NAME")} (${nextCode})")
}

android {
    namespace = "com.xinghou.weather"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xinghou.weather"
        minSdk = 26
        targetSdk = 35
        versionCode = versionProps.getProperty("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = versionProps.getProperty("VERSION_NAME") ?: "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        // release 启用 R8 收缩/优化：离线构建由根 build.gradle.kts 跳过 lint/注解提取任务，
        // 实测 debug APK 14.6MB → release 6.2MB，冷启动 Displayed 522ms → 193ms。
        // 使用 debug 签名便于本机安装体验（正式发布需替换正式签名配置）。
        release {
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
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
}

dependencies {
    implementation(project(":core:scene"))
    implementation(project(":core:weatherscene"))
    implementation(project(":core:model"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:weather"))
    implementation(project(":feature:locations"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.profileinstaller)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.benchmark.macro.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// 离线缓存仅有 ui-test 系列的 1.7.0 / 1.7.5 构件，统一对齐到 1.7.5 避免解析未缓存版本。
configurations.configureEach {
    resolutionStrategy.force(
        "androidx.compose.ui:ui-test-manifest:1.7.5",
        "androidx.compose.ui:ui-test-junit4:1.7.5",
    )
}
// 把签名后的 release APK 导出为根目录 XingHou.apk（显眼位置，直接安装体验）。
tasks.register("exportXinghouApk") {
    group = "build"
    description = "Assemble release and export the signed APK to the project root as XingHou.apk"
    dependsOn("assembleRelease")
    // 用 doLast 直接复制：仓库根目录含 Gradle 无法跟踪的系统文件，且避免与 AGP listing 任务输出目录冲突。
    doLast {
        val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
        if (!apk.isFile) throw GradleException("release APK not found: $apk")
        apk.copyTo(rootProject.projectDir.resolve("XingHou.apk"), overwrite = true)
        logger.lifecycle("XingHou.apk exported -> ${rootProject.projectDir.resolve("XingHou.apk")}")
    }
}
