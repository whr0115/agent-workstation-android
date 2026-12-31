package com.whr.agentworkstation.data

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class AppState(
    val sessions: List<ChatSession> = emptyList(),
    val currentSessionId: String? = null,
    val workspaces: List<Workspace> = emptyList(),
    val presets: List<ModelPreset> = defaultPresets(),
    val selectedPresetId: String = "deepseek",
    val scheduled: List<ScheduledTask> = emptyList(),
    val audit: List<AuditEntry> = emptyList(),
    val darkTheme: Boolean = false,
    val requireApproval: Boolean = true
)

fun defaultPresets(): List<ModelPreset> = listOf(
    ModelPreset(id = "deepseek", name = "DeepSeek V4.1 Flash", model = "deepseek-v4.1-flash"),
    ModelPreset(id = "deepseek-pro", name = "DeepSeek V4.1 Pro", model = "deepseek-v4.1-pro")
)

object ApprovalGate {
    private val waiters = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    suspend fun await(key: String): Boolean {
        val d = CompletableDeferred<Boolean>()
        waiters[key] = d
        return try {
            d.await()
        } finally {
            waiters.remove(key)
        }
    }

    fun resolve(key: String, ok: Boolean) {
        waiters.remove(key)?.complete(ok)
    }

    fun cancelAll() {
        waiters.values.forEach { it.complete(false) }
        waiters.clear()
    }
}

object AppStore {
    lateinit var app: Context
        private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val state = MutableStateFlow(AppState())
    val runningSession = MutableStateFlow<String?>(null)
    private var saveJob: Job? = null

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        load()
    }

    private fun file() = File(app.filesDir, "state.json")

    private fun load() {
        try {
            val f = file()
            if (!f.exists()) {
                val s = AppState()
                state.value = s
                return
            }
            val o = JSONObject(f.readText())
            val sessions = (o.optJSONArray("sessions") ?: JSONArray()).let { arr ->
                (0 until arr.length()).map { ChatSession.fromJson(arr.getJSONObject(it)) }
            }
            val workspaces = (o.optJSONArray("workspaces") ?: JSONArray()).let { arr ->
                (0 until arr.length()).map {
                    val w = arr.getJSONObject(it)
                    Workspace(w.optString("id"), w.optString("name"), w.optString("uri"), w.optString("path"))
                }
            }
            val presets = (o.optJSONArray("presets") ?: JSONArray()).let { arr ->
                (0 until arr.length()).map { ModelPreset.fromJson(arr.getJSONObject(it)) }
            }.ifEmpty { defaultPresets() }
            val scheduled = (o.optJSONArray("scheduled") ?: JSONArray()).let { arr ->
                (0 until arr.length()).map { ScheduledTask.fromJson(arr.getJSONObject(it)) }
            }
            val audit = (o.optJSONArray("audit") ?: JSONArray()).let { arr ->
                (0 until arr.length()).map { AuditEntry.fromJson(arr.getJSONObject(it)) }
            }
            state.value = AppState(
                sessions = sessions,
                currentSessionId = o.optString("currentSessionId").ifEmpty { sessions.firstOrNull()?.id },
                workspaces = workspaces,
                presets = presets,
                selectedPresetId = o.optString("selectedPresetId", "deepseek"),
                scheduled = scheduled,
                audit = audit,
                darkTheme = o.optBoolean("darkTheme", false),
                requireApproval = o.optBoolean("requireApproval", true)
            )
        } catch (e: Exception) {
            state.value = AppState()
        }
    }

    fun update(block: (AppState) -> AppState) {
        state.update(block)
        scheduleSave()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(250)
            persist()
        }
    }

    @Synchronized
    fun persist() {
        try {
            val s = state.value
            val o = JSONObject()
            o.put("sessions", JSONArray().also { arr -> s.sessions.forEach { arr.put(it.toJson()) } })
            o.put("currentSessionId", s.currentSessionId ?: "")
            o.put("workspaces", JSONArray().also { arr ->
                s.workspaces.forEach {
                    arr.put(JSONObject().put("id", it.id).put("name", it.name).put("uri", it.uri).put("path", it.path))
                }
            })
            o.put("presets", JSONArray().also { arr -> s.presets.forEach { arr.put(it.toJson()) } })
            o.put("selectedPresetId", s.selectedPresetId)
            o.put("scheduled", JSONArray().also { arr -> s.scheduled.forEach { arr.put(it.toJson()) } })
            o.put("audit", JSONArray().also { arr -> s.audit.takeLast(300).forEach { arr.put(it.toJson()) } })
            o.put("darkTheme", s.darkTheme)
            o.put("requireApproval", s.requireApproval)
            file().writeText(o.toString())
        } catch (_: Exception) {
        }
    }

    fun newSession(expert: String = "", title: String = "新任务"): String {
        val s = ChatSession(title = title, expert = expert)
        update { st ->
            st.copy(sessions = listOf(s) + st.sessions, currentSessionId = s.id)
        }
        return s.id
    }

    fun selectSession(id: String) = update { it.copy(currentSessionId = id) }

    fun deleteSession(id: String) = update { st ->
        val left = st.sessions.filter { it.id != id }
        st.copy(sessions = left, currentSessionId = if (st.currentSessionId == id) left.firstOrNull()?.id else st.currentSessionId)
    }

    fun togglePin(id: String) = update { st ->
        st.copy(sessions = st.sessions.map { if (it.id == id) it.copy(pinned = !it.pinned) else it })
    }

    fun renameSession(id: String, title: String) = update { st ->
        st.copy(sessions = st.sessions.map { if (it.id == id) it.copy(title = title) else it })
    }

    fun updateSession(id: String, block: (ChatSession) -> ChatSession) = update { st ->
        st.copy(sessions = st.sessions.map { if (it.id == id) block(it) else it })
    }

    fun addMessage(sessionId: String, msg: ChatMessage) {
        updateSession(sessionId) { it.copy(messages = it.messages + msg, updatedAt = System.currentTimeMillis()) }
    }

    fun updateMessage(sessionId: String, messageId: String, block: (ChatMessage) -> ChatMessage) {
        updateSession(sessionId) { s ->
            s.copy(messages = s.messages.map { if (it.id == messageId) block(it) else it })
        }
    }

    fun addAudit(entry: AuditEntry) = update { st ->
        st.copy(audit = (st.audit + entry).takeLast(300))
    }

    fun addWorkspace(ws: Workspace) = update { st ->
        if (st.workspaces.any { it.uri == ws.uri }) st
        else st.copy(workspaces = st.workspaces + ws)
    }

    fun removeWorkspace(id: String) = update { st ->
        st.copy(workspaces = st.workspaces.filter { it.id != id })
    }

    fun addPreset(preset: ModelPreset) = update { st ->
        st.copy(presets = st.presets + preset, selectedPresetId = preset.id)
    }

    fun updatePreset(preset: ModelPreset) = update { st ->
        st.copy(presets = st.presets.map { if (it.id == preset.id) preset else it })
    }

    fun deletePreset(id: String) = update { st ->
        if (st.presets.size <= 1) st
        else {
            val left = st.presets.filter { it.id != id }
            st.copy(presets = left, selectedPresetId = if (st.selectedPresetId == id) left.first().id else st.selectedPresetId)
        }
    }

    fun selectPreset(id: String) = update { it.copy(selectedPresetId = id) }

    fun addScheduled(task: ScheduledTask) = update { st -> st.copy(scheduled = st.scheduled + task) }

    fun updateScheduled(task: ScheduledTask) = update { st ->
        st.copy(scheduled = st.scheduled.map { if (it.id == task.id) task else it })
    }

    fun deleteScheduled(id: String) = update { st ->
        st.copy(scheduled = st.scheduled.filter { it.id != id })
    }

    fun setDarkTheme(dark: Boolean) = update { it.copy(darkTheme = dark) }

    fun setRequireApproval(on: Boolean) = update { it.copy(requireApproval = on) }

    fun approveToolCall(sessionId: String, assistantId: String, itemId: String, ok: Boolean) {
        updateMessage(sessionId, assistantId) { msg ->
            msg.copy(
                toolCalls = msg.toolCalls.map { tc ->
                    if (tc.id == itemId && tc.status == "WAITING_APPROVAL") {
                        tc.copy(status = if (ok) "RUNNING" else "DENIED", output = if (ok) tc.output else "用户拒绝了该操作")
                    } else tc
                }
            )
        }
        ApprovalGate.resolve(itemId, ok)
    }
}
