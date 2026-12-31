package com.whr.agentworkstation.agent

import com.whr.agentworkstation.capability.CapabilityHub
import com.whr.agentworkstation.data.AppStore
import com.whr.agentworkstation.data.ApprovalGate
import com.whr.agentworkstation.data.AuditEntry
import com.whr.agentworkstation.data.ChatMessage
import com.whr.agentworkstation.data.ChatSession
import com.whr.agentworkstation.data.Experts
import com.whr.agentworkstation.data.ToolCallItem
import com.whr.agentworkstation.llm.OpenAiClient
import com.whr.agentworkstation.policy.Policy
import com.whr.agentworkstation.tools.ToolRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object AgentEngine {
    private const val MAX_STEPS = 14

    fun systemPrompt(session: ChatSession): String {
        val expert = Experts.all.firstOrNull { it.id == session.expert }
        val workspaces = AppStore.state.value.workspaces
            .joinToString("\n") { "- id=${it.id} 名称=${it.name}" }
            .ifEmpty { "（尚未添加）" }
        return buildString {
            append("你是「星枢」，运行在 Android 手机上的本地 Agent 工作站，通过工具直接操作本机。\n")
            append("当前能力：Shizuku 命令执行=")
            append(if (CapabilityHub.shizukuGranted.value) "可用" else "不可用")
            append("；无障碍界面操控=")
            append(if (CapabilityHub.a11yEnabled.value) "可用" else "不可用")
            append("。\n")
            append("已授权工作区：\n").append(workspaces).append("\n")
            append("工作原则：\n")
            append("1. 优先使用工具获取真实信息，不要臆测文件内容或命令输出。\n")
            append("2. 复杂任务先简要规划再执行；失败时分析错误并重试，最多重试 2 次。\n")
            append("3. 涉及删除、覆盖、系统设置、操控其他应用的操作会在执行前请求用户审批，被拒绝时请换一种更安全的方式或说明原因。\n")
            append("4. 完成后用简洁中文汇报结果，列出产生的文件或关键输出。\n")
            if (expert != null) append("\n角色设定：").append(expert.systemPrompt).append("\n")
        }
    }

    private fun buildMessages(session: ChatSession, images: List<String> = emptyList()): JSONArray {
        val arr = JSONArray()
        arr.put(JSONObject().put("role", "system").put("content", systemPrompt(session)))
        val history = session.messages.takeLast(60)
        for (m in history) {
            if (m.role == "user") {
                arr.put(JSONObject().put("role", "user").put("content", m.content))
            } else if (m.role == "assistant") {
                val o = JSONObject().put("role", "assistant")
                o.put("content", if (m.content.isEmpty()) JSONObject.NULL else m.content)
                if (m.toolCalls.isNotEmpty()) {
                    val tcs = JSONArray()
                    m.toolCalls.forEach { tc ->
                        tcs.put(
                            JSONObject().put("id", tc.id).put("type", "function")
                                .put(
                                    "function",
                                    JSONObject().put("name", tc.name).put("arguments", tc.arguments.ifBlank { "{}" })
                                )
                        )
                    }
                    o.put("tool_calls", tcs)
                }
                arr.put(o)
                m.toolCalls.forEach { tc ->
                    val out = when {
                        tc.status == "DENIED" -> "用户拒绝了该操作"
                        tc.output.isEmpty() -> if (tc.status == "ERROR") "执行失败" else "（无输出）"
                        else -> tc.output
                    }
                    arr.put(JSONObject().put("role", "tool").put("tool_call_id", tc.id).put("content", out))
                }
            }
        }
        if (images.isNotEmpty()) {
            var lastUserIdx = -1
            for (i in arr.length() - 1 downTo 0) {
                if (arr.getJSONObject(i).optString("role") == "user") {
                    lastUserIdx = i
                    break
                }
            }
            if (lastUserIdx >= 0) {
                val text = arr.getJSONObject(lastUserIdx).optString("content")
                val parts = JSONArray()
                parts.put(JSONObject().put("type", "text").put("text", text))
                images.forEach { url ->
                    parts.put(
                        JSONObject().put("type", "image_url")
                            .put("image_url", JSONObject().put("url", url))
                    )
                }
                arr.getJSONObject(lastUserIdx).put("content", parts)
            }
        }
        return arr
    }

    private fun updateItem(sessionId: String, assistantId: String, itemId: String, block: (ToolCallItem) -> Unit) {
        AppStore.updateMessage(sessionId, assistantId) { msg ->
            msg.copy(
                toolCalls = msg.toolCalls.map { tc ->
                    if (tc.id == itemId) tc.copy().also(block) else tc
                }
            )
        }
    }

    suspend fun run(
        sessionId: String,
        userText: String,
        attachments: String = "",
        images: List<String> = emptyList(),
        background: Boolean = false
    ) {
        val session0 = AppStore.state.value.sessions.firstOrNull { it.id == sessionId } ?: return
        var fullText = if (attachments.isBlank()) userText else "$userText\n\n$attachments"
        if (images.isNotEmpty()) fullText += "\n[图片附件 ${images.size} 张]"
        AppStore.addMessage(sessionId, ChatMessage(role = "user", content = fullText))
        if (session0.title == "新任务" && userText.isNotBlank()) {
            AppStore.renameSession(sessionId, userText.take(18).replace('\n', ' '))
        }
        AppStore.runningSession.value = sessionId
        try {
            for (step in 0 until MAX_STEPS) {
                currentCoroutineContext().ensureActive()
                val session = AppStore.state.value.sessions.firstOrNull { it.id == sessionId } ?: break
                val st = AppStore.state.value
                val preset = st.presets.firstOrNull { it.id == st.selectedPresetId } ?: st.presets.first()
                if (preset.apiKey.isBlank()) {
                    AppStore.addMessage(
                        sessionId,
                        ChatMessage(
                            role = "assistant",
                            content = "尚未配置模型 API Key。请到「我的 → 模型与连接器」填写 API Key 后再试。"
                        )
                    )
                    break
                }
                val assistantId = UUID.randomUUID().toString()
                AppStore.addMessage(sessionId, ChatMessage(id = assistantId, role = "assistant", running = true))

                val contentBuf = StringBuilder()
                val reasoningBuf = StringBuilder()
                val result = try {
                    OpenAiClient.chat(
                        preset = preset,
                        messages = buildMessages(session, images),
                        tools = ToolRegistry.openAiTools(),
                        onDelta = { d ->
                            contentBuf.append(d)
                            val text = contentBuf.toString()
                            AppStore.updateMessage(sessionId, assistantId) { it.copy(content = text) }
                        },
                        onReasoning = { r ->
                            reasoningBuf.append(r)
                            val text = reasoningBuf.toString()
                            AppStore.updateMessage(sessionId, assistantId) { it.copy(reasoning = text) }
                        }
                    )
                } catch (e: CancellationException) {
                    AppStore.updateMessage(sessionId, assistantId) { it.copy(running = false) }
                    throw e
                } catch (e: Exception) {
                    AppStore.updateMessage(sessionId, assistantId) {
                        it.copy(
                            running = false,
                            content = (it.content + "\n\n[请求失败] ${e.message}").trim()
                        )
                    }
                    break
                }

                if (result.toolCalls.isEmpty()) {
                    val finalText = result.content.ifBlank { "（模型未返回内容）" }
                    AppStore.updateMessage(sessionId, assistantId) {
                        it.copy(running = false, content = finalText, reasoning = result.reasoning)
                    }
                    break
                }

                val items = result.toolCalls.map { raw ->
                    val tool = ToolRegistry.find(raw.name)
                    val args = try {
                        JSONObject(raw.arguments.ifBlank { "{}" })
                    } catch (e: Exception) {
                        JSONObject()
                    }
                    val risk = try {
                        tool?.riskFor(args) ?: Policy.Risk.MEDIUM
                    } catch (e: Exception) {
                        Policy.Risk.MEDIUM
                    }
                    ToolCallItem(
                        id = raw.id,
                        name = raw.name,
                        arguments = raw.arguments.ifBlank { "{}" },
                        risk = risk.name,
                        status = "PENDING"
                    )
                }
                AppStore.updateMessage(sessionId, assistantId) {
                    it.copy(running = false, content = result.content, reasoning = result.reasoning, toolCalls = items)
                }
                for (item in items) {
                    currentCoroutineContext().ensureActive()
                    executeToolCall(sessionId, assistantId, item, background)
                }
            }
        } finally {
            AppStore.runningSession.value = null
            AppStore.persist()
        }
    }

    private suspend fun executeToolCall(sessionId: String, assistantId: String, item: ToolCallItem, background: Boolean) {
        val tool = ToolRegistry.find(item.name)
        if (tool == null) {
            updateItem(sessionId, assistantId, item.id) {
                it.status = "ERROR"
                it.output = "未知工具: ${item.name}"
            }
            return
        }
        val args = try {
            JSONObject(item.arguments.ifBlank { "{}" })
        } catch (e: Exception) {
            JSONObject()
        }
        val risk = try {
            tool.riskFor(args)
        } catch (e: Exception) {
            Policy.Risk.MEDIUM
        }
        var approved = true
        if (Policy.needsApproval(risk, AppStore.state.value.requireApproval)) {
            if (background) {
                if (risk == Policy.Risk.HIGH) {
                    updateItem(sessionId, assistantId, item.id) {
                        it.status = "DENIED"
                        it.output = "后台定时任务禁止高风险操作，请在 App 内手动执行"
                    }
                    AppStore.addAudit(
                        AuditEntry(tool = item.name, args = item.arguments.take(300), risk = risk.name, approved = false, output = "后台任务拒绝高风险操作")
                    )
                    return
                }
                approved = true
            } else {
                updateItem(sessionId, assistantId, item.id) {
                    it.status = "WAITING_APPROVAL"
                    it.risk = risk.name
                }
                approved = ApprovalGate.await(item.id)
            }
        }
        if (!approved) {
            updateItem(sessionId, assistantId, item.id) {
                it.status = "DENIED"
                it.output = "用户拒绝了该操作"
            }
            AppStore.addAudit(
                AuditEntry(tool = item.name, args = item.arguments.take(300), risk = risk.name, approved = false, output = "用户拒绝")
            )
            return
        }
        val output = try {
            tool.execute(args)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            "执行异常: ${e.message}"
        }
        val status = if (output.startsWith("执行异常") || output.contains("安全策略禁止")) "ERROR" else "DONE"
        updateItem(sessionId, assistantId, item.id) {
            it.status = status
            it.risk = risk.name
            it.output = output.take(8000)
        }
        AppStore.addAudit(
            AuditEntry(tool = item.name, args = item.arguments.take(300), risk = risk.name, approved = true, output = output.take(300))
        )
    }
}
