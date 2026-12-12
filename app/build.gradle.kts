import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // AGP 9 内置 Kotlin，不需要（也不能）再应用 org.jetbrains.kotlin.android
    alias(libs.plugins.kotlin.compose)
}

// release 签名凭据只放在本地 keystore.properties（不入库），避免把密码写进构建脚本。
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) load(FileInputStream(file))
}

android {
    namespace = "com.fly2x.metrics"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.fly2x.metrics"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
    }

    // 本地/CI 配置了正式密钥就使用正式签名；没有时回退到 debug 签名，保证 CI 默认也能产出可安装 APK。
    val hasReleaseKeystore = keystoreProperties.getProperty("storePassword") != null
    val releaseSigning = if (hasReleaseKeystore) signingConfigs.create("release") {
        storeFile = rootProject.file(keystoreProperties.getProperty("storeFile") ?: "keystore/fly2x-release.p12")
        storePassword = keystoreProperties.getProperty("storePassword")
        keyAlias = keystoreProperties.getProperty("keyAlias") ?: "fly2x-release"
        keyPassword = keystoreProperties.getProperty("keyPassword")
    } else signingConfigs.getByName("debug")

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
        }
        getByName("release") {
            // 只做代码/资源裁剪，不混淆（见 proguard-rules.pro 的 -dontobfuscate）
            isMinifyEnabled = true
            isShrinkResources = true
            // 正式 release 密钥；与 debug 签名不同，首次安装需先卸载旧包。
            signingConfig = releaseSigning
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.tooling.preview)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.json)
}
