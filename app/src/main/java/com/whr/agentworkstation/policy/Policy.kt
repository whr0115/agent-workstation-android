package com.whr.agentworkstation.policy

object Policy {
    enum class Risk(val label: String) {
        NONE("无需确认"), LOW("低风险"), MEDIUM("中风险"), HIGH("高风险")
    }

    data class Verdict(val risk: Risk, val reason: String)

    private val hardBlock = listOf(
        "rm -rf /", "rm -rf /*", "mkfs", "dd if=", "wipe", "reboot", "shutdown", "poweroff",
        "pm uninstall com.android", "pm disable com.android", "pm uninstall android",
        "settings put global", "settings put secure", "su -c", " su ", "chmod 777 /",
        "pm uninstall com.whr.agentworkstation", ":(){ :|:& };:"
    )

    private val metaChars = listOf(";", "|", "&", "`", "$(", ">", "<", "\n")

    private val readOnlyPrefixes = listOf(
        "ls", "cat", "pwd", "echo", "head", "tail", "wc", "grep", "find", "du", "df",
        "date", "whoami", "id", "uname", "ps", "stat", "file", "basename", "dirname",
        "sort", "uniq", "cut", "tr", "which", "dumpsys", "getprop", "pm list",
        "cmd package list", "cmd package query", "settings get", "pm path", "pm dump"
    )

    private val mediumPrefixes = listOf(
        "mkdir", "touch", "cp", "mv", "ln", "tar", "unzip", "zip", "sed", "awk", "find"
    )

    fun analyzeShell(command: String): Verdict {
        val cmd = command.trim()
        if (cmd.isEmpty()) return Verdict(Risk.NONE, "空命令")
        val lower = cmd.lowercase()

        hardBlock.firstOrNull { lower.contains(it) }?.let {
            return Verdict(Risk.HIGH, "命中危险命令黑名单：$it")
        }
        if (metaChars.any { cmd.contains(it) }) {
            return Verdict(Risk.HIGH, "包含管道、重定向或命令拼接等元字符，需完整确认")
        }
        val first = cmd.substringBefore(' ')
        return when {
            readOnlyPrefixes.any { lower == it || lower.startsWith("$it ") || lower.startsWith("$it\t") } ->
                Verdict(Risk.LOW, "只读查询命令")
            first == "rm" -> Verdict(Risk.HIGH, "删除操作")
            first == "pm" && (lower.contains("install") || lower.contains("uninstall") ||
                lower.contains("disable") || lower.contains("enable") || lower.contains("clear")) ->
                Verdict(Risk.HIGH, "应用包管理操作")
            first == "am" -> Verdict(Risk.HIGH, "启动或控制应用组件")
            first == "input" -> Verdict(Risk.HIGH, "模拟界面输入")
            first == "settings" || first == "setprop" || first == "svc" -> Verdict(Risk.HIGH, "修改系统设置")
            first == "kill" || first == "pkill" || first == "am force-stop" -> Verdict(Risk.HIGH, "结束进程")
            mediumPrefixes.any { lower == it || lower.startsWith("$it ") } -> Verdict(Risk.MEDIUM, "文件写入或处理")
            else -> Verdict(Risk.MEDIUM, "需要执行的 shell 命令")
        }
    }

    fun needsApproval(risk: Risk, requireApproval: Boolean): Boolean {
        if (!requireApproval) return risk == Risk.HIGH
        return risk == Risk.HIGH || risk == Risk.MEDIUM
    }
}
