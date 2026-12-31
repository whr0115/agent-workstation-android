package com.whr.agentworkstation.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whr.agentworkstation.agent.AgentRunner
import com.whr.agentworkstation.data.AppStore
import com.whr.agentworkstation.data.ChatMessage
import com.whr.agentworkstation.data.ChatSession
import com.whr.agentworkstation.data.Experts
import com.whr.agentworkstation.data.Expert
import com.whr.agentworkstation.data.ModelPreset
import com.whr.agentworkstation.data.ToolCallItem
import org.json.JSONObject
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    sessionId: String,
    session: ChatSession,
    running: Boolean,
    presets: List<ModelPreset>,
    selectedPresetId: String,
    onManageModels: () -> Unit,
    onOpenSchedule: () -> Unit
) {
    val ctx = LocalContext.current
    var input by remember { mutableStateOf("") }
    var attachments by remember { mutableStateOf(listOf<String>()) }
    var attachLabels by remember { mutableStateOf(listOf<String>()) }
    var images by remember { mutableStateOf(listOf<String>()) }
    var imageLabels by remember { mutableStateOf(listOf<String>()) }
    var sheet by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val modelName = presets.firstOrNull { it.id == selectedPresetId }?.name ?: "未配置模型"

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            readTextAttachment(ctx, uri)?.let { (label, text) ->
                attachments = attachments + text
                attachLabels = attachLabels + label
            }
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        uris.forEach { uri ->
            uriToDataUrl(ctx, uri)?.let { url ->
                images = images + url
                imageLabels = imageLabels + "图片 ${images.size}"
            }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            bitmapToDataUrl(bmp)?.let { url ->
                images = images + url
                imageLabels = imageLabels + "拍照 ${images.size}"
            }
        }
    }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) input = (input + " " + text).trim()
    }

    fun speak() {
        try {
            speechLauncher.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出你的指令")
                }
            )
        } catch (e: Exception) {
            Toast.makeText(ctx, "当前设备不支持语音识别", Toast.LENGTH_SHORT).show()
        }
    }

    fun send() {
        if (running) return
        val text = input.trim()
        if (text.isEmpty() && attachments.isEmpty() && images.isEmpty()) return
        val attText = attachments.joinToString("\n\n")
        val imgs = images.toList()
        input = ""
        attachments = emptyList()
        attachLabels = emptyList()
        images = emptyList()
        imageLabels = emptyList()
        AgentRunner.start(sessionId, text.ifEmpty { "请查看我发送的附件" }, attText, imgs)
    }

    LaunchedEffect(
        session.messages.size,
        session.messages.lastOrNull()?.content?.length,
        session.messages.lastOrNull()?.toolCalls?.size
    ) {
        if (session.messages.isNotEmpty()) {
            listState.animateScrollToItem(session.messages.size - 1)
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (session.messages.isEmpty()) {
                item { WelcomeBlock(onPick = { input = it }) }
            }
            items(session.messages, key = { it.id }) { msg ->
                if (msg.role == "user") {
                    UserBubble(msg)
                } else {
                    AssistantMessage(msg) { itemId, ok ->
                        AppStore.approveToolCall(sessionId, msg.id, itemId, ok)
                    }
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            if (attachLabels.isNotEmpty() || imageLabels.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    itemsIndexed(attachLabels) { idx, label ->
                        AttachmentChip(label) {
                            attachments = attachments.toMutableList().also { it.removeAt(idx) }
                            attachLabels = attachLabels.toMutableList().also { it.removeAt(idx) }
                        }
                    }
                    itemsIndexed(imageLabels) { idx, label ->
                        AttachmentChip(label) {
                            images = images.toMutableList().also { it.removeAt(idx) }
                            imageLabels = imageLabels.toMutableList().also { it.removeAt(idx) }
                        }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        maxLines = 5,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        decorationBox = { inner ->
                            Box {
                                if (input.isEmpty()) {
                                    Text(
                                        "发消息或按住说话...",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                inner()
                            }
                        }
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { sheet = "plus" }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Add, "更多", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.weight(1f))
                        if (running) {
                            IconButton(onClick = { AgentRunner.stop() }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.StopCircle, "停止", tint = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { sheet = "model" }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Bolt, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(3.dp))
                                Text(modelName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
                                Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { speak() }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.Mic, "语音输入", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(4.dp))
                            FilledIconButton(
                                onClick = { send() },
                                enabled = input.isNotBlank() || attachments.isNotEmpty() || images.isNotEmpty(),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, "发送")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }

    if (sheet != null) {
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            when (sheet) {
                "plus" -> PlusSheet(
                    onCamera = {
                        sheet = null
                        try {
                            cameraLauncher.launch(null)
                        } catch (e: Exception) {
                            Toast.makeText(ctx, "无法打开相机", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onImages = {
                        sheet = null
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onFiles = {
                        sheet = null
                        filePicker.launch(arrayOf("*/*"))
                    },
                    onExpert = { sheet = "expert" },
                    onSkill = { sheet = "skill" },
                    onConnector = { sheet = null; onManageModels() },
                    onSchedule = { sheet = null; onOpenSchedule() },
                    onRecorder = { sheet = null; speak() }
                )
                "model" -> ModelSheet(
                    presets = presets,
                    selectedId = selectedPresetId,
                    onSelect = { AppStore.selectPreset(it); sheet = null },
                    onManage = { sheet = null; onManageModels() }
                )
                "expert" -> ExpertSheet(
                    onPick = { e ->
                        AppStore.updateSession(sessionId) { it.copy(expert = e.id) }
                        sheet = null
                        Toast.makeText(ctx, "已切换专家：${e.name}", Toast.LENGTH_SHORT).show()
                    }
                )
                "skill" -> SkillSheet(
                    onPick = { s ->
                        input = s.systemPrompt
                        sheet = null
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AttachmentChip(label: String, onRemove: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.widthIn(max = 130.dp))
            IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, "移除", Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun WelcomeBlock(onPick: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Bolt, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(12.dp))
        Text("有什么可以帮你？", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("本地执行 · 可审批 · 可审计", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        listOf("查看工作区里的文件", "列出已安装的第三方应用", "检查设备状态").forEach { s ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { onPick(s) }
            ) {
                Text(s, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun UserBubble(msg: ChatMessage) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                msg.content,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun AssistantMessage(msg: ChatMessage, onApprove: (String, Boolean) -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showReasoning by remember(msg.id) { mutableStateOf(false) }
    var copied by remember(msg.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
            if (msg.running) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
            } else {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(4.dp))
            Text(
                if (msg.running) "执行中" else "已完成",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!msg.running) {
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (msg.reasoning.isNotBlank()) {
            Text(
                if (showReasoning) "▾ 思考过程" else "▸ 思考过程",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showReasoning = !showReasoning }
                    .padding(vertical = 2.dp)
            )
            if (showReasoning) {
                Text(
                    msg.reasoning,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
        if (msg.content.isNotBlank()) {
            androidx.compose.foundation.text.selection.SelectionContainer {
                MarkdownText(msg.content, Modifier.fillMaxWidth())
            }
        }
        msg.toolCalls.forEach { tc -> ToolCallCard(tc, onApprove) }
        if (!msg.running && (msg.content.isNotBlank() || msg.toolCalls.isNotEmpty())) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(msg.content))
                        copied = true
                        Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        "复制",
                        Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { shareText(ctx, msg.content) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Share, "分享", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ToolCallCard(item: ToolCallItem, onApprove: (String, Boolean) -> Unit) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(toolIcon(item.name), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    toolName(item.name),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(shape = RoundedCornerShape(6.dp), color = riskBg(item.risk)) {
                    Text(
                        riskLabel(item.risk),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                argsPreview(item),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (item.status == "WAITING_APPROVAL") 12 else 2,
                overflow = TextOverflow.Ellipsis
            )
            when (item.status) {
                "WAITING_APPROVAL" -> {
                    Text(
                        "该操作需要你的确认",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApprove(item.id, true) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(34.dp)
                        ) { Text("允许本次") }
                        OutlinedButton(
                            onClick = { onApprove(item.id, false) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(34.dp)
                        ) { Text("拒绝") }
                    }
                }
                "RUNNING" -> Text(
                    "执行中…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp)
                )
                "DONE", "ERROR", "DENIED" -> {
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            statusLabel(item.status),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.status == "DONE") Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (expanded) "收起输出" else "查看输出",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { expanded = !expanded }
                                .padding(4.dp)
                        )
                    }
                    if (expanded) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            Text(
                                item.output.ifEmpty { "（无输出）" },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlusSheet(
    onCamera: () -> Unit,
    onImages: () -> Unit,
    onFiles: () -> Unit,
    onExpert: () -> Unit,
    onSkill: () -> Unit,
    onConnector: () -> Unit,
    onSchedule: () -> Unit,
    onRecorder: () -> Unit
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction("拍照", Icons.Rounded.CameraAlt, Modifier.weight(1f), onCamera)
            QuickAction("照片 / 视频", Icons.Rounded.Image, Modifier.weight(1f), onImages)
            QuickAction("添加文件", Icons.Rounded.AttachFile, Modifier.weight(1f), onFiles)
        }
        Spacer(Modifier.height(10.dp))
        SheetRow("专家", Icons.Rounded.SmartToy, onExpert)
        SheetRow("技能", Icons.Rounded.Bolt, onSkill)
        SheetRow("连接器", Icons.Rounded.Extension, onConnector)
        SheetRow("定时任务", Icons.Rounded.Schedule, onSchedule)
        SheetRow("录音笔", Icons.Rounded.GraphicEq, onRecorder)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            Modifier.padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SheetRow(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ModelSheet(
    presets: List<ModelPreset>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onManage: () -> Unit
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text("选择模型", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
        presets.forEach { p ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(p.id) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = p.id == selectedId, onClick = { onSelect(p.id) })
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(p.model, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        TextButton(onClick = onManage) { Text("管理模型与 OpenAI 兼容端点") }
    }
}

@Composable
private fun ExpertSheet(onPick: (Expert) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text("选择专家", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
        Experts.all.forEach { e ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPick(e) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) { Text(e.emoji) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(e.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(e.desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SkillSheet(onPick: (Expert) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text("选择技能（填入指令）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
        Experts.skills.forEach { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPick(s) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) { Text(s.emoji) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(s.desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun toolName(name: String): String = when (name) {
    "run_shell" -> "执行命令"
    "list_dir" -> "浏览目录"
    "read_file" -> "读取文件"
    "write_file" -> "写入文件"
    "list_workspaces" -> "工作区列表"
    "list_apps" -> "应用列表"
    "open_app" -> "启动应用"
    "device_info" -> "设备信息"
    "ui_dump" -> "读取界面"
    "ui_click_text" -> "点击文字"
    "ui_click" -> "点击坐标"
    "ui_swipe" -> "滑动屏幕"
    "ui_input" -> "输入文字"
    "ui_global" -> "系统按键"
    else -> name
}

private fun toolIcon(name: String): ImageVector = when {
    name == "run_shell" -> Icons.Rounded.Terminal
    name.startsWith("ui_") -> Icons.Rounded.PhoneAndroid
    name == "list_apps" || name == "open_app" -> Icons.Rounded.PhoneAndroid
    name == "list_dir" || name == "list_workspaces" -> Icons.Rounded.FolderOpen
    name == "read_file" || name == "write_file" -> Icons.Rounded.Description
    else -> Icons.Rounded.Build
}

private fun riskLabel(risk: String): String = when (risk) {
    "NONE" -> "无需确认"
    "LOW" -> "低风险"
    "MEDIUM" -> "中风险"
    "HIGH" -> "高风险"
    else -> risk
}

@Composable
private fun riskBg(risk: String): Color = when (risk) {
    "MEDIUM" -> Color(0x33F59E0B)
    "HIGH" -> Color(0x33EF4444)
    else -> MaterialTheme.colorScheme.surfaceVariant
}

private fun statusLabel(status: String): String = when (status) {
    "DONE" -> "已完成"
    "ERROR" -> "执行失败"
    "DENIED" -> "已拒绝"
    else -> status
}

private fun argsPreview(item: ToolCallItem): String {
    return try {
        val o = JSONObject(item.arguments.ifBlank { "{}" })
        val keys = o.keys()
        val sb = StringBuilder()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = o.optString(k)
            if (sb.isNotEmpty()) sb.append("\n")
            sb.append(k).append(": ").append(v.take(400))
        }
        sb.toString().ifEmpty { item.arguments }
    } catch (e: Exception) {
        item.arguments
    }
}

private fun shareText(ctx: Context, text: String) {
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        ctx.startActivity(Intent.createChooser(intent, "分享").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}

private fun displayName(ctx: Context, uri: Uri): String {
    var name = uri.lastPathSegment ?: "文件"
    try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx)?.let { name = it }
            }
        }
    } catch (_: Exception) {
    }
    return name
}

private fun readTextAttachment(ctx: Context, uri: Uri): Pair<String, String>? {
    return try {
        val label = displayName(ctx, uri)
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.size > 120_000) {
            val text = bytes.copyOfRange(0, 120_000).toString(Charsets.UTF_8)
            return label to "【附件 $label（内容过长已截断）】\n$text"
        }
        val sample = bytes.take(1024)
        if (sample.count { it == 0.toByte() } > 16) {
            return label to "【附件 $label】为二进制文件（${bytes.size} 字节），无法作为文本读取"
        }
        label to "【附件 $label】\n${String(bytes, Charsets.UTF_8)}"
    } catch (e: Exception) {
        null
    }
}

private fun bitmapToDataUrl(bmp: Bitmap): String? {
    return try {
        val max = 1024
        val scale = minOf(1f, max.toFloat() / maxOf(bmp.width, bmp.height))
        val w = (bmp.width * scale).toInt().coerceAtLeast(1)
        val h = (bmp.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos)
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        "data:image/jpeg;base64,$b64"
    } catch (e: Exception) {
        null
    }
}

private fun uriToDataUrl(ctx: Context, uri: Uri): String? {
    return try {
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        bitmapToDataUrl(bmp)
    } catch (e: Exception) {
        null
    }
}
