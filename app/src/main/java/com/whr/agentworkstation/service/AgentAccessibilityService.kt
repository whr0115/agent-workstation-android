package com.whr.agentworkstation.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AgentAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun dumpTree(limit: Int = 140): String {
        val root = rootInActiveWindow ?: return "当前无法获取窗口内容"
        val sb = StringBuilder()
        var count = 0
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || count >= limit) return
            count++
            val text = node.text?.toString()?.take(60) ?: ""
            val desc = node.contentDescription?.toString()?.take(40) ?: ""
            val cls = node.className?.toString()?.substringAfterLast('.') ?: ""
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val flags = buildString {
                if (node.isClickable) append(" clickable")
                if (node.isEditable) append(" editable")
                if (node.isScrollable) append(" scrollable")
            }
            if (text.isNotEmpty() || desc.isNotEmpty() || flags.isNotEmpty()) {
                sb.append("  ".repeat(minOf(depth, 8))).append("[").append(cls).append("]")
                if (text.isNotEmpty()) sb.append(" text=\"").append(text).append("\"")
                if (desc.isNotEmpty()) sb.append(" desc=\"").append(desc).append("\"")
                sb.append(" bounds=(").append(bounds.left).append(",").append(bounds.top)
                    .append(",").append(bounds.right).append(",").append(bounds.bottom).append(")")
                sb.append(flags).append("\n")
            }
            for (i in 0 until node.childCount) {
                if (count >= limit) break
                walk(node.getChild(i), depth + 1)
            }
        }
        walk(root, 0)
        return if (sb.isEmpty()) "界面无可读节点" else sb.toString()
    }

    private fun findNode(node: AccessibilityNodeInfo?, pred: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null) return null
        if (pred(node)) return node
        for (i in 0 until node.childCount) {
            val c = findNode(node.getChild(i), pred)
            if (c != null) return c
        }
        return null
    }

    fun clickText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findNode(root) { n ->
            (n.text?.toString()?.contains(text) == true || n.contentDescription?.toString()?.contains(text) == true)
        } ?: return false
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        return (target ?: node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun clickAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long = 300): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun inputText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun global(action: String): Boolean {
        val code = when (action) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            else -> return false
        }
        return performGlobalAction(code)
    }
}
