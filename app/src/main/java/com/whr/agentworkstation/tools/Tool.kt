package com.whr.agentworkstation.tools

import com.whr.agentworkstation.policy.Policy
import org.json.JSONArray
import org.json.JSONObject

interface AgentTool {
    val name: String
    val description: String
    val risk: Policy.Risk
    fun schema(): JSONObject
    suspend fun execute(args: JSONObject): String
    fun riskFor(args: JSONObject): Policy.Risk = risk
}

fun schema(required: List<String> = emptyList(), props: JSONObject = JSONObject()): JSONObject =
    JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(required))

fun prop(type: String, desc: String): JSONObject =
    JSONObject().put("type", type).put("description", desc)

object ToolRegistry {
    val tools: List<AgentTool> by lazy {
        listOf(
            ListWorkspacesTool, ListDirTool, ReadFileTool, WriteFileTool, RunShellTool,
            ListAppsTool, OpenAppTool, DeviceInfoTool,
            UiDumpTool, UiClickTextTool, UiClickTool, UiSwipeTool, UiInputTool, UiGlobalTool
        )
    }

    fun find(name: String): AgentTool? = tools.firstOrNull { it.name == name }

    fun openAiTools(): JSONArray {
        val arr = JSONArray()
        tools.forEach { t ->
            arr.put(
                JSONObject().put("type", "function").put(
                    "function",
                    JSONObject().put("name", t.name)
                        .put("description", t.description)
                        .put("parameters", t.schema())
                )
            )
        }
        return arr
    }
}
