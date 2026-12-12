package com.fly2x.metrics.di

import android.content.Context
import com.fly2x.metrics.data.apps.InstalledAppsProvider
import com.fly2x.metrics.data.log.SyncLogStore
import com.fly2x.metrics.data.manual.ManualEntryStore
import com.fly2x.metrics.data.remote.Fly2xApi
import com.fly2x.metrics.data.settings.SettingsRepository
import com.fly2x.metrics.data.usage.UsageStatsCollector
import com.fly2x.metrics.domain.AutoSyncGate
import com.fly2x.metrics.domain.RecordBuilder
import com.fly2x.metrics.domain.SyncUseCase

/**
 * 手写依赖容器：个人小工程，不引入 Hilt/KSP，减少构建失败面。
 * 所有依赖懒加载，进程内单例。
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val manualEntryStore: ManualEntryStore by lazy { ManualEntryStore(appContext) }
    val syncLogStore: SyncLogStore by lazy { SyncLogStore(appContext) }

    val usageStatsCollector: UsageStatsCollector by lazy { UsageStatsCollector(appContext) }
    val installedAppsProvider: InstalledAppsProvider by lazy { InstalledAppsProvider(appContext) }

    val api: Fly2xApi by lazy { Fly2xApi() }
    val recordBuilder: RecordBuilder by lazy { RecordBuilder() }

    val syncUseCase: SyncUseCase by lazy {
        SyncUseCase(
            settingsRepository = settingsRepository,
            manualEntryStore = manualEntryStore,
            usageStatsCollector = usageStatsCollector,
            recordBuilder = recordBuilder,
            api = api,
            syncLogStore = syncLogStore,
        )
    }

    val autoSyncGate: AutoSyncGate by lazy {
        AutoSyncGate(
            settingsRepository = settingsRepository,
            syncUseCase = syncUseCase,
        )
    }
}
