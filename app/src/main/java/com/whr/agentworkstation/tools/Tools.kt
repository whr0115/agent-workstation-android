package com.whr.agentworkstation.tools

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.documentfile.provider.DocumentFile
import com.whr.agentworkstation.capability.CapabilityHub
import com.whr.agentworkstation.data.AppStore
import com.whr.agentworkstation.data.Workspace
import com.whr.agentworkstation.policy.Policy
import com.whr.agentworkstation.service.AgentAccessibilityService
import org.json.JSONObject
import java.io.File

private val ctx: Context
    get() = AppStore.app

private fun workspaces(): List<Workspace> = AppStore.state.value.workspaces

private fun pickWorkspace(id: String?): Workspace? =
    workspaces().firstOrNull { it.id == id } ?: workspaces().firstOrNull()

private fun treeOf(ws: Workspace): DocumentFile? =
    try {
        DocumentFile.fromTreeUri(ctx, Uri.parse(ws.uri))
    } catch (e: Throwable) {
        null
    }

private fun findDoc(tree: DocumentFile, path: String): DocumentFile? {
    var cur: DocumentFile = tree
    for (seg in path.split('/').filter { it.isNotEmpty() && it != "." }) {
        cur = cur.findFile(seg) ?: return null
    }
    return cur
}

private fun humanSize(bytes: Long): String = when {
    bytes >= 1 shl 20 -> String.format("%.1f MB", bytes / 1048576.0)
    bytes >= 1 shl 10 -> String.format("%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

object ListWorkspacesTool : AgentTool {
    override val name = "list_workspaces"
    override val description = "列出用户已授权的工作区目录（多目录工作区）"
    override val risk = Policy.Risk.NONE
    override fun schema(): JSONObject = schema()
    override suspend fun execute(args: JSONObject): String {
        val list = workspaces()
        if (list.isEmpty()) return "尚未添加工作区。请用户在 App 的「我的 → 多目录工作区」中添加目录。"
        return list.joinToString("\n") { "- id=${it.id} name=${it.name}" +
            (if (it.path.isNotEmpty()) " path=${it.path}" else " (SAF 目录授权)") }
    }
}

object ListDirTool : AgentTool {
    override val name = "list_dir"
    override val description = "列出某个工作区目录下的文件列表，支持子路径"
    override val risk = Policy.Risk.NONE
    override fun schema(): JSONObject = schema(
        props = JSONObject()
            .put("workspace_id", prop("string", "工作区 id，可省略，默认第一个工作区"))
            .put("path", prop("string", "相对工作区的子路径，或以 / 开头的绝对路径，省略表示工作区根目录"))
    )

    override suspend fun execute(args: JSONObject): String {
        val path = args.optString("path").trim()
        if (path.startsWith("/")) {
            val f = File(path)
            if (!f.exists()) return "路径不存在: $path"
            val files = f.listFiles() ?: return "无法列出: $path"
            return files.take(200).joinToString("\n") { item ->
                val type = if (item.isDirectory) "DIR " else "FILE"
                "$type ${item.name}${if (item.isDirectory) "/" else "  (${humanSize(item.length())})"}"
            }.ifEmpty { "(空目录)" }
        }
        val ws = pickWorkspace(args.optString("workspace_id").ifEmpty { null })
            ?: return "尚未添加工作区，请用户先添加目录"
        val tree = treeOf(ws) ?: return "工作区授权已失效，请重新添加"
        val dir = if (path.isEmpty()) tree else findDoc(tree, path)
            ?: return "目录不存在: $path"
        val children = dir.listFiles()
        return children.take(200).joinToString("\n") { item ->
            val type = if (item.isDirectory) "DIR " else "FILE"
            "$type ${item.name}${if (item.isDirectory) "/" else "  (${humanSize(item.length())})"}"
        }.ifEmpty { "(空目录)" }
    }
}

object ReadFileTool : AgentTool {
    override val name = "read_file"
    override val description = "读取工作区中的文本文件内容，最多读取约 20 万个字符"
    override val risk = Policy.Risk.LOW
    override fun schema(): JSONObject = schema(
        required = listOf("path"),
        props = JSONObject()
            .put("workspace_id", prop("string", "工作区 id，可省略"))
            .put("path", prop("string", "相对工作区的路径，或以 / 开头的绝对路径"))
    )

    override suspend fun execute(args: JSONObject): String {
        val path = args.optString("path").trim()
        if (path.isEmpty()) return "缺少 path 参数"
        val text: String = if (path.startsWith("/")) {
            val f = File(path)
            if (!f.exists() || !f.isFile) return "文件不存在: $path"
            if (f.length() > 2_000_000) return "文件过大 (${humanSize(f.length())})，请改用 run_shell 分段读取"
            f.readText()
        } else {
            val ws = pickWorkspace(args.optString("workspace_id").ifEmpty { null })
                ?: return "尚未添加工作区"
            val tree = treeOf(ws) ?: return "工作区授权已失效"
            val doc = findDoc(tree, path) ?: return "文件不存在: $path"
            if (!doc.isFile) return "不是文件: $path"
            val input = ctx.contentResolver.openInputStream(doc.uri) ?: return "无法打开文件"
            input.use { it.readBytes().toString(Charsets.UTF_8) }
        }
        return if (text.length > 200_000) text.take(200_000) + "\n...[内容过长已截断]" else text
    }
}

object WriteFileTool : AgentTool {
    override val name = "write_file"
    override val description = "在工作区创建或覆盖写入文本文件，自动创建父目录"
    override val risk = Policy.Risk.MEDIUM
    override fun riskFor(args: JSONObject): Policy.Risk =
        if (args.optString("path").trim().startsWith("/")) Policy.Risk.HIGH else Policy.Risk.MEDIUM

    override fun schema(): JSONObject = schema(
        required = listOf("path", "content"),
        props = JSONObject()
            .put("workspace_id", prop("string", "工作区 id，可省略"))
            .put("path", prop("string", "相对工作区路径，或 / 开头的绝对路径"))
            .put("content", prop("string", "要写入的完整文本内容"))
    )

    override suspend fun execute(args: JSONObject): String {
        val path = args.optString("path").trim()
        val content = args.optString("content")
        if (path.isEmpty()) return "缺少 path 参数"
        if (path.startsWith("/")) {
            val f = File(path)
            f.parentFile?.mkdirs()
            f.writeText(content)
            return "已写入 $path (${content.length} 字符)"
        }
        val ws = pickWorkspace(args.optString("workspace_id").ifEmpty { null })
            ?: return "尚未添加工作区"
        val tree = treeOf(ws) ?: return "工作区授权已失效"
        val segs = path.split('/').filter { it.isNotEmpty() }
        if (segs.isEmpty()) return "无效路径"
        var cur: DocumentFile = tree
        for (i in 0 until segs.size - 1) {
            val seg = segs[i]
            cur = cur.findFile(seg) ?: (cur.createDirectory(seg) ?: return "无法创建目录 $seg")
        }
        val fileName = segs.last()
        val file = cur.findFile(fileName) ?: (cur.createFile("text/plain", fileName) ?: return "无法创建文件 $fileName")
        val out = ctx.contentResolver.openOutputStream(file.uri, "wt") ?: return "无法打开写入流"
        out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
        return "已写入 $path (${content.length} 字符)"
    }
}

object RunShellTool : AgentTool {
    override val name = "run_shell"
    override val description = "通过 Shizuku 以 ADB shell 权限执行一条命令（如 ls、pm、dumpsys、am 等），返回退出码与输出"
    override val risk = Policy.Risk.MEDIUM
    override fun riskFor(args: JSONObject): Policy.Risk =
        Policy.analyzeShell(args.optString("command")).risk

    override fun schema(): JSONObject = schema(
        required = listOf("command"),
        props = JSONObject().put("command", prop("string", "要执行的 shell 命令"))
    )

    override suspend fun execute(args: JSONObject): String {
        val cmd = args.optString("command")
        if (cmd.isBlank()) return "缺少 command 参数"
        val verdict = Policy.analyzeShell(cmd)
        if (verdict.reason.contains("黑名单")) return "命令被安全策略禁止：${verdict.reason}"
        val r = CapabilityHub.shell(cmd)
        val sb = StringBuilder()
        sb.append("exit=").append(r.code).append('\n')
        if (r.stdout.isNotBlank()) sb.append(r.stdout.trimEnd()).append('\n')
        if (r.stderr.isNotBlank()) sb.append("[stderr] ").append(r.stderr.trimEnd())
        return sb.toString().trim()
    }
}

object ListAppsTool : AgentTool {
    override val name = "list_apps"
    override val description = "列出手机中已安装的可启动应用（包名与应用名），可按关键字过滤"
    override val risk = Policy.Risk.LOW
    override fun schema(): JSONObject = schema(
        props = JSONObject().put("filter", prop("string", "可选，按应用名或包名过滤的关键字"))
    )

    override suspend fun execute(args: JSONObject): String {
        val filter = args.optString("filter").lowercase()
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val acts = try {
            pm.queryIntentActivities(intent, 0)
        } catch (e: Throwable) {
            return "查询失败: ${e.message}"
        }
        val rows = acts.map {
            it.activityInfo.packageName to (it.loadLabel(pm)?.toString() ?: "")
        }.distinctBy { it.first }.sortedBy { it.second }
        val filtered = if (filter.isEmpty()) rows else rows.filter {
            it.first.lowercase().contains(filter) || it.second.lowercase().contains(filter)
        }
        if (filtered.isEmpty()) return "没有匹配的应用"
        return filtered.take(200).joinToString("\n") { "${it.second}  ${it.first}" }
    }
}

object OpenAppTool : AgentTool {
    override val name = "open_app"
    override val description = "根据包名启动一个应用"
    override val risk = Policy.Risk.MEDIUM
    override fun schema(): JSONObject = schema(
        required = listOf("package"),
        props = JSONObject().put("package", prop("string", "应用包名，例如 com.tencent.mm"))
    )

    override suspend fun execute(args: JSONObject): String {
        val pkg = args.optString("package").trim()
        if (pkg.isEmpty()) return "缺少 package 参数"
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)
            ?: return "未找到可启动的应用: $pkg"
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
            "已启动 $pkg"
        } catch (e: Throwable) {
            "启动失败: ${e.message}"
        }
    }
}

object DeviceInfoTool : AgentTool {
    override val name = "device_info"
    override val description = "获取设备型号、Android 版本、电量、内存与存储概况"
    override val risk = Policy.Risk.NONE
    override fun schema(): JSONObject = schema()
    override suspend fun execute(args: JSONObject): String {
        val sb = StringBuilder()
        sb.append("厂商/型号: ${Build.MANUFACTURER} ${Build.MODEL}\n")
        sb.append("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
        try {
            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            sb.append("电量: ${bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%\n")
        } catch (_: Throwable) {
        }
        try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            sb.append("内存: 可用 ${humanSize(mi.availMem)} / 总计 ${humanSize(mi.totalMem)}\n")
        } catch (_: Throwable) {
        }
        try {
            val stat = StatFs(Environment.getDataDirectory().path)
            sb.append("存储: 可用 ${humanSize(stat.availableBytes)} / 总计 ${humanSize(stat.totalBytes)}\n")
        } catch (_: Throwable) {
        }
        sb.append("Shizuku: ${if (CapabilityHub.shizukuGranted.value) "已授权" else "未授权"}\n")
        sb.append("无障碍: ${if (CapabilityHub.a11yEnabled.value) "已开启" else "未开启"}\n")
        sb.append("工作区数量: ${workspaces().size}")
        return sb.toString()
    }
}

private fun a11y(): AgentAccessibilityService? = AgentAccessibilityService.instance

private const val A11Y_HINT = "无障碍服务未开启。请用户在「我的 → 权限与能力」中开启「星枢界面操作」无障碍服务后重试。"

object UiDumpTool : AgentTool {
    override val name = "ui_dump"
    override val description = "读取当前屏幕的界面控件树（文本、描述、位置、可点击/可输入标记），用于定位要操作的控件"
    override val risk = Policy.Risk.LOW
    override fun schema(): JSONObject = schema()
    override suspend fun execute(args: JSONObject): String {
        val s = a11y() ?: return A11Y_HINT
        return s.dumpTree()
    }
}

object UiClickTextTool : AgentTool {
    override val name = "ui_click_text"
    override val description = "在当前屏幕查找包含指定文字的控件并点击"
    override val risk = Policy.Risk.HIGH
    override fun schema(): JSONObject = schema(
        required = listOf("text"),
        props = JSONObject().put("text", prop("string", "控件上显示的文字或无障碍描述"))
    )

    override suspend fun execute(args: JSONObject): String {
        val s = a11y() ?: return A11Y_HINT
        val text = args.optString("text")
        if (text.isEmpty()) return "缺少 text 参数"
        return if (s.clickText(text)) "已点击包含「$text」的控件" else "未找到可点击的「$text」控件"
    }
}

object UiClickTool : AgentTool {
    override val name = "ui_click"
    override val description = "按屏幕坐标点击（像素）"
    override val risk = Policy.Risk.HIGH
    override fun schema(): JSONObject = schema(
        required = listOf("x", "y"),
        props = JSONObject()
            .put("x", prop("number", "屏幕 x 坐标（像素）"))
            .put("y", prop("number", "屏幕 y 坐标（像素）"))
    )

    override suspend fun execute(args: JSONObject): String {
        val s = a11y() ?: return A11Y_HINT
        val x = args.optDouble("x", -1.0).toFloat()
        val y = args.optDouble("y", -1.0).toFloat()
        if (x < 0 || y < 0) return "坐标无效"
        return if (s.clickAt(x, y)) "已在 ($x, $y) 点击" else "点击失败"
    }
}

object UiSwipeTool : AgentTool {
    override val name = "ui_swipe"
    override val description = "从起点滑动到终点（像素），用于滚动列表或翻页"
    override val risk = Policy.Risk.HIGH
    override fun schema(): JSONObject = schema(
        required = listOf("x1", "y1", "x2", "y2"),
        props = JSONObject()
            .put("x1", prop("number", "起点 x"))
            .put("y1", prop("number", "起点 y"))
            .put("x2", prop("number", "终点 x"))
            .put("y2", prop("number", "终点 y"))
    )

    override suspend fun execute(args: JSONObject): String {
        val s = a11y() ?: return A11Y_HINT
        val ok = s.swipe(
            args.optDouble("x1", 0.0).toFloat(), args.optDouble("y1", 0.0).toFloat(),
            args.optDouble("x2", 0.0).toFloat(), args.optDouble("y2", 0.0).toFloat()
        )
        return if (ok) "已滑动" else "滑动失败"
    }
}

object UiInputTool : AgentTool {
    override val name = "ui_input"
    override val description = "向当前获得焦点的输入框写入文字"
    override val risk = Policy.Risk.HIGH
    override fun schema(): JSONObject = schema(
        required = listOf("text"),
        props = JSONObject().put("text", prop("string", "要输入的文字"))
    )

    override suspend fun execute(args: JSONObject): String {
        val s = a11y() ?: return A11Y_HINT
        val text = args.optString("text")
        return if (s.inputText(text)) "已输入文字" else "没有获得焦点的输入框，请先点击输入框"
    }
}

object UiGlobalTool : AgentTool {
    override val name = "ui_global"
    override val description = "执行系统级操作：back（返回）、home（回桌面）、recents（最近任务）、notifications（通知栏）"
    override val risk = Policy.Risk.HIGH
    override fun schema(): JSONObject = schema(
        required = listOf("action"),
        props = JSONObject().put("action", prop("string", "back / home / recents / notifications"))
    )

    override suspend fun execute(args: JSONObject): String {
        val s = a11y() ?: return A11Y_HINT
        val action = args.optString("action")
        return if (s.global(action)) "已执行 $action" else "未知操作: $action"
    }
}
