package com.fly2x.metrics

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.fly2x.metrics.ui.AppRoot
import com.fly2x.metrics.ui.theme.Fly2xTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val container by lazy { (application as Fly2xApp).container }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Fly2xTheme {
                AppRoot(container = container)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 每天 08:00 后首次进入前台时检查并补传；闸门内部会判断开关与当日是否已检查
        lifecycleScope.launch {
            runCatching { container.autoSyncGate.checkAndBackfill() }
        }
    }
}
