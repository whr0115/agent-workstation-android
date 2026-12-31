package com.whr.agentworkstation.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whr.agentworkstation.agent.AgentRunner
import com.whr.agentworkstation.capability.CapabilityHub
import com.whr.agentworkstation.data.AppState
import com.whr.agentworkstation.data.AppStore
import com.whr.agentworkstation.data.ChatSession
import com.whr.agentworkstation.data.Experts
import com.whr.agentworkstation.data.ModelPreset
import com.whr.agentworkstation.data.ScheduledTask
import com.whr.agentworkstation.data.Workspace
import com.whr.agentworkstation.scheduler.Scheduler
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun relTime(ts: Long): String {
    val diff = System.currentTimeMillis() - ts
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3_600_000 -> "${diff / 60_000} 分钟前"
        diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
        else -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(ts))
    }
}

@Composable
fun MainScreen() {
    val state by AppStore.state.collectAsState()
    val runningId by AppStore.runningSession.collectAsState()
    var tab by remember { mutableStateOf("tasks") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val currentSession = state.sessions.firstOrNull { it.id == state.currentSessionId }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.width(300.dp)
            ) {
                DrawerContent(
                    state = state,
                    runningId = runningId,
                    onClose = { scope.launch { drawerState.close() } },
                    onNewTask = {
                        AppStore.newSession()
                        tab = "tasks"
                        scope.launch { drawerState.close() }
                    },
                    onOpenSchedule = { tab = "schedule"; scope.launch { drawerState.close() } },
                    onOpenDiscover = { tab = "discover"; scope.launch { drawerState.close() } },
                    onOpenMe = { tab = "me"; scope.launch { drawerState.close() } },
                    onSelectSession = { id ->
                        AppStore.selectSession(id)
                        tab = "tasks"
                        scope.launch { drawerState.close() }
                    }
                )
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                BottomBar(tab = tab, onSelect = { tab = it })
            }
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                TopBar(
                    title = when (tab) {
                        "tasks" -> currentSession?.title ?: "新任务"
                        "schedule" -> "定时任务"
                        "discover" -> "发现"
                        else -> "我的"
                    },
                    subtitle = if (tab == "tasks") "本地工作站" else "",
                    session = if (tab == "tasks") currentSession else null,
                    onMenu = { scope.launch { drawerState.open() } },
                    onNew = {
                        AppStore.newSession()
                        tab = "tasks"
                    },
                    onRename = { t -> currentSession?.let { AppStore.renameSession(it.id, t) } },
                    onDelete = { currentSession?.let { AppStore.deleteSession(it.id) } },
                    onPin = { currentSession?.let { AppStore.togglePin(it.id) } }
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (tab) {
                        "tasks" -> {
                            val sid = state.currentSessionId
                            val sess = state.sessions.firstOrNull { it.id == sid }
                            if (sid == null || sess == null) {
                                EmptyTaskView(onNew = { AppStore.newSession() })
                            } else {
                                ChatScreen(
                                    sessionId = sid,
                                    session = sess,
                                    running = runningId == sid,
                                    presets = state.presets,
                                    selectedPresetId = state.selectedPresetId,
                                    onManageModels = { tab = "me" },
                                    onOpenSchedule = { tab = "schedule" }
                                )
                            }
                        }
                        "schedule" -> SchedulePage()
                        "discover" -> DiscoverPage(onUse = { expertId, prompt ->
                            val id = AppStore.newSession(expert = expertId)
                            tab = "tasks"
                            if (prompt.isNotBlank()) AgentRunner.start(id, prompt)
                        })
                        else -> MePage(state)
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerContent(
    state: AppState,
    runningId: String?,
    onClose: () -> Unit,
    onNewTask: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenMe: () -> Unit,
    onSelectSession: (String) -> Unit
) {
    val pinned = state.sessions.filter { it.pinned }.sortedByDescending { it.updatedAt }
    val recent = state.sessions.filter { !it.pinned }.sortedByDescending { it.updatedAt }
    Column(
        Modifier
            .fillMaxHeight()
            .padding(horizontal = 10.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Computer, null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("本地工作站", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.MenuOpen, "收起", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        DrawerItem(Icons.Rounded.Add, "新建任务", onNewTask)
        DrawerItem(Icons.Rounded.Schedule, "定时任务", onOpenSchedule)
        DrawerItem(Icons.Rounded.Explore, "发现", onOpenDiscover)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            if (pinned.isNotEmpty()) {
                SectionLabel("置顶")
                pinned.forEach { s ->
                    SessionRow(s, selected = s.id == state.currentSessionId, running = runningId == s.id, onClick = { onSelectSession(s.id) })
                }
            }
            if (recent.isNotEmpty()) {
                SectionLabel("最近")
                recent.forEach { s ->
                    SessionRow(s, selected = s.id == state.currentSessionId, running = runningId == s.id, onClick = { onSelectSession(s.id) })
                }
            }
            if (pinned.isEmpty() && recent.isEmpty()) {
                Text("还没有任务，点击「新建任务」开始。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenMe)
                .padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text("W", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("whr0115", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text("本地版 v1.0.0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DrawerItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Row(
        Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SessionRow(session: ChatSession, selected: Boolean, running: Boolean, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                session.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (running) {
                Text("●", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp))
            } else {
                Text(relTime(session.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { menu = true }, modifier = Modifier.size(28.dp)) {
                if (session.pinned) {
                    Icon(Icons.Rounded.PushPin, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Icon(Icons.Rounded.MoreHoriz, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(if (session.pinned) "取消置顶" else "置顶") }, onClick = { menu = false; AppStore.togglePin(session.id) })
            DropdownMenuItem(text = { Text("删除") }, onClick = { menu = false; AppStore.deleteSession(session.id) })
        }
    }
}

@Composable
private fun TopBar(
    title: String,
    subtitle: String,
    session: ChatSession?,
    onMenu: () -> Unit,
    onNew: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onPin: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onMenu) {
            Icon(Icons.Rounded.Menu, "菜单")
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton(onClick = onNew) {
            Icon(Icons.Rounded.Add, "新建")
        }
        if (session != null) {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreHoriz, "更多")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("重命名") }, onClick = { menu = false; showRename = true })
                    DropdownMenuItem(text = { Text(if (session.pinned) "取消置顶" else "置顶") }, onClick = { menu = false; onPin() })
                    DropdownMenuItem(text = { Text("删除任务") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
    if (showRename) {
        var text by remember { mutableStateOf(session?.title ?: "") }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("重命名任务") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("标题") }) },
            confirmButton = {
                TextButton(onClick = { onRename(text.ifBlank { "新任务" }); showRename = false }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun BottomBar(tab: String, onSelect: (String) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        NavigationBarItem(
            selected = tab == "tasks",
            onClick = { onSelect("tasks") },
            icon = { Icon(Icons.Rounded.Computer, null) },
            label = { Text("任务") }
        )
        NavigationBarItem(
            selected = tab == "schedule",
            onClick = { onSelect("schedule") },
            icon = { Icon(Icons.Rounded.Schedule, null) },
            label = { Text("定时任务") }
        )
        NavigationBarItem(
            selected = tab == "discover",
            onClick = { onSelect("discover") },
            icon = { Icon(Icons.Rounded.Explore, null) },
            label = { Text("发现") }
        )
        NavigationBarItem(
            selected = tab == "me",
            onClick = { onSelect("me") },
            icon = { Icon(Icons.Rounded.Person, null) },
            label = { Text("我的") }
        )
    }
}

@Composable
private fun EmptyTaskView(onNew: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("有什么可以帮你？", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "我可以读写你授权的工作区文件、执行命令、管理应用，还可以在授权后操控界面。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onNew, shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("新建任务")
        }
    }
}

@Composable
private fun SchedulePage() {
    val state by AppStore.state.collectAsState()
    val ctx = LocalContext.current
    var showAdd by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Button(
            onClick = { showAdd = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("新建定时任务")
        }
        Spacer(Modifier.height(12.dp))
        if (state.scheduled.isEmpty()) {
            Text(
                "还没有定时任务。到点后会在后台自动执行；后台模式自动放行中低风险操作，高风险操作会被拒绝，需在 App 内手动执行。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        state.scheduled.forEach { task ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(task.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                String.format(Locale.getDefault(), "%02d:%02d 每天", task.hour, task.minute),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = task.enabled, onCheckedChange = { on ->
                            val t = task.copy(enabled = on)
                            AppStore.updateScheduled(t)
                            if (on) Scheduler.schedule(ctx, t) else Scheduler.cancel(ctx, t.id)
                        })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(task.prompt, style = MaterialTheme.typography.bodySmall)
                    if (task.lastRunAt > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "上次执行 ${relTime(task.lastRunAt)}：${task.lastResult.take(80)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        TextButton(onClick = {
                            AppStore.deleteScheduled(task.id)
                            Scheduler.cancel(ctx, task.id)
                        }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    if (showAdd) {
        AddScheduleDialog(
            onDismiss = { showAdd = false },
            onAdd = { t ->
                AppStore.addScheduled(t)
                Scheduler.schedule(ctx, t)
                showAdd = false
            }
        )
    }
}

@Composable
private fun AddScheduleDialog(onDismiss: () -> Unit, onAdd: (ScheduledTask) -> Unit) {
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var hour by remember { mutableStateOf("09") }
    var minute by remember { mutableStateOf("00") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建定时任务") },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("要执行的任务指令") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = hour, onValueChange = { hour = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("时") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    OutlinedTextField(value = minute, onValueChange = { minute = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("分") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && prompt.isNotBlank(),
                onClick = {
                    val h = hour.toIntOrNull()?.coerceIn(0, 23) ?: 9
                    val m = minute.toIntOrNull()?.coerceIn(0, 59) ?: 0
                    onAdd(ScheduledTask(title = title.trim(), prompt = prompt.trim(), hour = h, minute = m))
                }
            ) { Text("创建") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun DiscoverPage(onUse: (String, String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("专家", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Experts.all.forEach { e ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clickable { onUse(e.id, "") },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) { Text(e.emoji, style = MaterialTheme.typography.titleMedium) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(e.desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("技能", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Experts.skills.forEach { s ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clickable { onUse("general", s.systemPrompt) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) { Text(s.emoji, style = MaterialTheme.typography.titleMedium) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(s.desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun MePage(state: AppState) {
    val ctx = LocalContext.current
    var showAddModel by remember { mutableStateOf(false) }
    var editPreset by remember { mutableStateOf<ModelPreset?>(null) }
    val shizukuAvail by CapabilityHub.shizukuAvailable.collectAsState()
    val shizukuGranted by CapabilityHub.shizukuGranted.collectAsState()
    val a11y by CapabilityHub.a11yEnabled.collectAsState()
    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?.let { Uri.decode(it) } ?: "工作区"
            AppStore.addWorkspace(Workspace(name = name, uri = uri.toString()))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        SectionTitle("模型与连接器")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                state.presets.forEach { p ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { AppStore.selectPreset(p.id); editPreset = p }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = p.id == state.selectedPresetId, onClick = { AppStore.selectPreset(p.id) })
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "${p.model} · ${p.baseUrl}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { showAddModel = true }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("添加模型 / OpenAI 兼容端点", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        SectionTitle("权限与能力")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(14.dp)) {
                CapabilityRow(
                    icon = Icons.Rounded.Terminal,
                    title = "Shizuku（ADB shell）",
                    status = when {
                        shizukuGranted -> "已授权，可执行命令"
                        shizukuAvail -> "服务运行中，未授权"
                        else -> "未运行"
                    },
                    actionLabel = when {
                        shizukuGranted -> "重新检测"
                        shizukuAvail -> "申请授权"
                        else -> "启动指引"
                    },
                    action = {
                        if (shizukuGranted) {
                            CapabilityHub.refresh(ctx)
                        } else if (shizukuAvail) {
                            CapabilityHub.requestShizukuPermission(1001)
                        } else {
                            try {
                                val intent = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                if (intent != null) {
                                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    ctx.startActivity(intent)
                                } else {
                                    ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            } catch (_: Exception) {
                            }
                        }
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                CapabilityRow(
                    icon = Icons.Rounded.TouchApp,
                    title = "无障碍服务",
                    status = if (a11y) "已开启，可操控界面" else "未开启",
                    actionLabel = if (a11y) "已开启" else "去开启",
                    action = {
                        ctx.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("中高风险操作需人工审批", style = MaterialTheme.typography.bodyMedium)
                        Text("关闭后仍会拦截黑名单与拼接命令", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = state.requireApproval, onCheckedChange = { AppStore.setRequireApproval(it) })
                }
            }
        }

        SectionTitle("多目录工作区")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(14.dp)) {
                if (state.workspaces.isEmpty()) {
                    Text(
                        "尚未添加目录。添加后 Agent 可在授权目录内读写文件。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                state.workspaces.forEach { w ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Icon(Icons.Rounded.Folder, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(w.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { AppStore.removeWorkspace(w.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Delete, "删除", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                TextButton(onClick = { treeLauncher.launch(null) }) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("添加目录")
                }
            }
        }

        SectionTitle("审计日志")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(14.dp)) {
                if (state.audit.isEmpty()) {
                    Text("暂无记录", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.audit.takeLast(15).reversed().forEach { a ->
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(
                            "${relTime(a.time)} · ${a.tool} · ${a.risk} · ${if (a.approved) "已允许" else "已拒绝"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            a.args.take(120),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        SectionTitle("外观")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Settings, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text("深色模式", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = state.darkTheme, onCheckedChange = { AppStore.setDarkTheme(it) })
            }
        }

        SectionTitle("关于")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Code, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("星枢 v1.0.0", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "运行在 Android 上的本地 Agent 工作站。权限模型：SAF 多目录工作区 + Shizuku shell + 无障碍界面操控，不包含 root 能力。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showAddModel) {
        ModelDialog(
            preset = null,
            onDismiss = { showAddModel = false },
            onSave = { AppStore.addPreset(it); showAddModel = false },
            onDelete = null
        )
    }
    editPreset?.let { p ->
        ModelDialog(
            preset = p,
            onDismiss = { editPreset = null },
            onSave = { AppStore.updatePreset(it); editPreset = null },
            onDelete = { AppStore.deletePreset(p.id); editPreset = null }
        )
    }
}

@Composable
private fun CapabilityRow(
    icon: ImageVector,
    title: String,
    status: String,
    actionLabel: String,
    action: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = action) { Text(actionLabel) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelDialog(
    preset: ModelPreset?,
    onDismiss: () -> Unit,
    onSave: (ModelPreset) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(preset?.name ?: "") }
    var baseUrl by remember { mutableStateOf(preset?.baseUrl ?: "https://api.deepseek.com/v1") }
    var apiKey by remember { mutableStateOf(preset?.apiKey ?: "") }
    var model by remember { mutableStateOf(preset?.model ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (preset == null) "添加模型" else "编辑模型") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("显示名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL（OpenAI 兼容）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("模型名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("删除该模型", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank(),
                onClick = {
                    val p = preset?.copy(name = name.trim(), baseUrl = baseUrl.trim(), apiKey = apiKey.trim(), model = model.trim())
                        ?: ModelPreset(name = name.trim(), baseUrl = baseUrl.trim(), apiKey = apiKey.trim(), model = model.trim())
                    onSave(p)
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
