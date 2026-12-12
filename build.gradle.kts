// 根构建脚本：只声明插件版本，具体配置在 app/build.gradle.kts
// 注意：AGP 9 起内置 Kotlin 支持，不能再应用 org.jetbrains.kotlin.android。
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
