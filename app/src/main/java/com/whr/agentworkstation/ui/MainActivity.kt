package com.whr.agentworkstation.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.whr.agentworkstation.capability.CapabilityHub
import com.whr.agentworkstation.data.AppStore
import com.whr.agentworkstation.ui.theme.AppTheme
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        CapabilityHub.refresh(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppStore.init(applicationContext)
        try {
            Shizuku.addRequestPermissionResultListener(shizukuListener)
        } catch (_: Throwable) {
        }
        setContent {
            val state by AppStore.state.collectAsState()
            AppTheme(dark = state.darkTheme) {
                MainScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        CapabilityHub.refresh(this)
    }

    override fun onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuListener)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }
}
