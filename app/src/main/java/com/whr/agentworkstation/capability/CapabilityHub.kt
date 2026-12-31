package com.whr.agentworkstation.capability

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.whr.agentworkstation.service.AgentAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

object CapabilityHub {
    val shizukuAvailable = MutableStateFlow(false)
    val shizukuGranted = MutableStateFlow(false)
    val a11yEnabled = MutableStateFlow(false)

    fun refresh(context: Context) {
        val ping = try {
            Shizuku.pingBinder()
        } catch (e: Throwable) {
            false
        }
        shizukuAvailable.value = ping
        shizukuGranted.value = ping && try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Throwable) {
            false
        }
        a11yEnabled.value = isAccessibilityEnabled(context)
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        } catch (e: Throwable) {
            null
        } ?: return false
        val full = "${context.packageName}/${AgentAccessibilityService::class.java.name}"
        val short = "${context.packageName}/.service.AgentAccessibilityService"
        return enabled.split(':').any { it == full || it == short }
    }

    fun requestShizukuPermission(code: Int) {
        try {
            Shizuku.requestPermission(code)
        } catch (_: Throwable) {
        }
    }

    data class ShellResult(val code: Int, val stdout: String, val stderr: String)

    suspend fun shell(command: String, timeoutMs: Long = 30000): ShellResult = withContext(Dispatchers.IO) {
        if (!shizukuGranted.value) {
            return@withContext ShellResult(-1, "", "未获得 Shizuku 授权，请先在「我的 → 权限与能力」中完成授权")
        }
        try {
            val proc = newShizukuProcess(command)
            val out = StringBuilder()
            val err = StringBuilder()
            val t1 = thread {
                proc.inputStream.bufferedReader().use { r -> r.forEachLine { out.append(it).append('\n') } }
            }
            val t2 = thread {
                proc.errorStream.bufferedReader().use { r -> r.forEachLine { err.append(it).append('\n') } }
            }
            val finished = proc.waitForTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) proc.destroy()
            t1.join(500)
            t2.join(500)
            val code = if (finished) {
                try {
                    proc.exitValue()
                } catch (e: Throwable) {
                    -3
                }
            } else -2
            ShellResult(code, out.toString().take(12000), err.toString().take(4000))
        } catch (e: Throwable) {
            ShellResult(-1, "", "执行失败: ${e.message}")
        }
    }

    private fun newShizukuProcess(command: String): ShizukuRemoteProcess {
        val m = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        m.isAccessible = true
        return m.invoke(null, arrayOf("sh", "-c", command), null, null) as ShizukuRemoteProcess
    }
}
