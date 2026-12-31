package com.whr.agentworkstation.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Workspace(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val uri: String,
    val path: String = ""
)

data class ToolCallItem(
    val id: String,
    val name: String,
    val arguments: String,
    var risk: String = "MEDIUM",
    var status: String = "PENDING", // PENDING / WAITING_APPROVAL / DONE / DENIED / ERROR
    var output: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("arguments", arguments)
        .put("risk", risk).put("status", status).put("output", output)

    companion object {
        fun fromJson(o: JSONObject): ToolCallItem = ToolCallItem(
            id = o.optString("id"),
            name = o.optString("name"),
            arguments = o.optString("arguments"),
            risk = o.optString("risk", "MEDIUM"),
            status = o.optString("status", "DONE"),
            output = o.optString("output")
        )
    }
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // user / assistant
    val content: String = "",
    val reasoning: String = "",
    val toolCalls: List<ToolCallItem> = emptyList(),
    val running: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("role", role).put("content", content)
        .put("reasoning", reasoning).put("running", running).put("createdAt", createdAt)
        .put("toolCalls", JSONArray().also { arr -> toolCalls.forEach { arr.put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject): ChatMessage {
            val arr = o.optJSONArray("toolCalls") ?: JSONArray()
            val calls = (0 until arr.length()).map { ToolCallItem.fromJson(arr.getJSONObject(it)) }
            return ChatMessage(
                id = o.optString("id"),
                role = o.optString("role", "assistant"),
                content = o.optString("content"),
                reasoning = o.optString("reasoning"),
                toolCalls = calls,
                running = o.optBoolean("running", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis())
            )
        }
    }
}

data class ChatSession(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String = "新任务",
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val expert: String = "",
    val messages: List<ChatMessage> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("pinned", pinned)
        .put("createdAt", createdAt).put("updatedAt", updatedAt).put("expert", expert)
        .put("messages", JSONArray().also { arr -> messages.forEach { arr.put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject): ChatSession {
            val arr = o.optJSONArray("messages") ?: JSONArray()
            val msgs = (0 until arr.length()).map { ChatMessage.fromJson(arr.getJSONObject(it)) }
            return ChatSession(
                id = o.optString("id"),
                title = o.optString("title", "新任务"),
                pinned = o.optBoolean("pinned", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                expert = o.optString("expert"),
                messages = msgs
            )
        }
    }
}

data class ScheduledTask(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val prompt: String,
    val hour: Int = 9,
    val minute: Int = 0,
    val enabled: Boolean = true,
    val lastRunAt: Long = 0,
    val lastResult: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("prompt", prompt)
        .put("hour", hour).put("minute", minute).put("enabled", enabled)
        .put("lastRunAt", lastRunAt).put("lastResult", lastResult)

    companion object {
        fun fromJson(o: JSONObject): ScheduledTask = ScheduledTask(
            id = o.optString("id"), title = o.optString("title"),
            prompt = o.optString("prompt"), hour = o.optInt("hour", 9),
            minute = o.optInt("minute", 0), enabled = o.optBoolean("enabled", true),
            lastRunAt = o.optLong("lastRunAt"), lastResult = o.optString("lastResult")
        )
    }
}

data class AuditEntry(
    val id: String = UUID.randomUUID().toString().take(8),
    val time: Long = System.currentTimeMillis(),
    val tool: String,
    val args: String,
    val risk: String,
    val approved: Boolean,
    val output: String
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("time", time).put("tool", tool).put("args", args)
        .put("risk", risk).put("approved", approved).put("output", output)

    companion object {
        fun fromJson(o: JSONObject): AuditEntry = AuditEntry(
            id = o.optString("id"), time = o.optLong("time"), tool = o.optString("tool"),
            args = o.optString("args"), risk = o.optString("risk"),
            approved = o.optBoolean("approved"), output = o.optString("output")
        )
    }
}

data class ModelPreset(
    val id: String = UUID.randomUUID().toString().take(6),
    val name: String,
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiKey: String = "",
    val model: String = "deepseek-v4.1-flash"
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("baseUrl", baseUrl)
        .put("apiKey", apiKey).put("model", model)

    companion object {
        fun fromJson(o: JSONObject): ModelPreset = ModelPreset(
            id = o.optString("id"), name = o.optString("name"),
            baseUrl = o.optString("baseUrl", "https://api.deepseek.com/v1"),
            apiKey = o.optString("apiKey"), model = o.optString("model", "deepseek-v4.1-flash")
        )
    }
}

data class Expert(
    val id: String,
    val name: String,
    val desc: String,
    val emoji: String,
    val systemPrompt: String
)

object Experts {
    val all = listOf(
        Expert("general", "通用助手", "日常问答、资料整理与写作", "✦", "你是一个高效、严谨的通用助手，擅长把复杂任务拆解并落地完成。"),
        Expert("coder", "代码专家", "读写仓库、修复问题、编写与运行测试", "⌘", "你是资深软件工程师，擅长阅读代码库、定位问题、编写修复并验证。优先给出可运行的改动。"),
        Expert("doc", "文档专家", "长文总结、结构化报告、翻译", "✎", "你是文档与写作专家，输出结构清晰、重点突出，善用表格与分级标题。"),
        Expert("data", "数据分析", "表格分析、统计、可视化建议", "▤", "你是数据分析专家，善于从数据中提炼结论，注明口径与计算过程。"),
        Expert("ops", "系统运维", "手机与应用管理、命令执行与排查", "⚙", "你是 Android 系统运维助手，熟悉 adb shell、pm、am、dumpsys 等命令，操作谨慎并对高风险命令保持警觉。")
    )
    val skills = listOf(
        Expert("s_sum", "文档摘要", "把工作区里的文档提炼成要点与行动项", "≡", "请阅读工作区内所有文档，整理成「核心结论 / 待办事项 / 风险」三段式摘要。"),
        Expert("s_rep", "整理目录", "按规则重命名归档工作区文件", "❐", "请扫描工作区目录，按文件类型与修改时间整理归档，并在完成后输出变更清单。"),
        Expert("s_apk", "安装包体检", "检查已装应用与 APK 信息", "◈", "列出本机已安装的第三方应用，按包名排序，标出可更新的应用。")
    )
}
