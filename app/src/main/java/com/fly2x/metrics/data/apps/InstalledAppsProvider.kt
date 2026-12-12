package com.fly2x.metrics.data.apps

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 本机可启动的应用（有桌面图标），用于包名映射的下拉选择。 */
data class InstalledApp(
    val packageName: String,
    val label: String,
)

/**
 * 读取已安装应用列表。
 *
 * 只查有 LAUNCHER 入口的应用，避免把大量系统服务包塞进下拉菜单；
 * Android 11+ 需要在 Manifest 的 `<queries>` 里声明 MAIN/LAUNCHER 才能看到它们。
 */
class InstalledAppsProvider(private val context: Context) {

    suspend fun load(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val manager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        // 注意不能用 MATCH_DEFAULT_ONLY：桌面图标的 intent-filter 通常没有 CATEGORY_DEFAULT
        val resolved = runCatching {
            manager.queryIntentActivities(intent, 0)
        }.getOrElse { emptyList() }

        resolved.mapNotNull { info ->
            val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
            if (packageName == context.packageName) return@mapNotNull null
            val label = runCatching { info.loadLabel(manager).toString() }
                .getOrElse { packageName }
            InstalledApp(packageName = packageName, label = label)
        }
            .distinctBy { it.packageName }
            .sortedWith(compareBy({ it.label.lowercase() }, { it.packageName }))
    }
}
