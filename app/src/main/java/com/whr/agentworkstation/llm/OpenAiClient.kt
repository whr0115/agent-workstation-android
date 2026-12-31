package com.whr.agentworkstation.llm

import com.whr.agentworkstation.data.ModelPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RawToolCall(val id: String, val name: String, val arguments: String)

data class LlmResult(
    val content: String,
    val reasoning: String,
    val toolCalls: List<RawToolCall>,
    val finishReason: String
)

private class ToolAccum {
    var id = ""
    var name = ""
    val args = StringBuilder()
}

object OpenAiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun chat(
        preset: ModelPreset,
        messages: JSONArray,
        tools: JSONArray?,
        onDelta: (String) -> Unit = {},
        onReasoning: (String) -> Unit = {}
    ): LlmResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("model", preset.model)
            .put("messages", messages)
            .put("stream", true)
            .put("temperature", 0.6)
        if (tools != null && tools.length() > 0) body.put("tools", tools)

        val base = preset.baseUrl.trim().trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${preset.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val err = try {
                    resp.body?.string() ?: ""
                } catch (_: Exception) {
                    ""
                }
                throw RuntimeException("HTTP ${resp.code}: ${err.take(500)}")
            }
            val content = StringBuilder()
            val reasoning = StringBuilder()
            val toolCalls = LinkedHashMap<Int, ToolAccum>()
            var finish = ""
            val source = resp.body!!.source()
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break
                if (data.isEmpty()) continue
                try {
                    val obj = JSONObject(data)
                    val choices = obj.optJSONArray("choices") ?: continue
                    val c = choices.optJSONObject(0) ?: continue
                    c.optString("finish_reason").takeIf { it.isNotEmpty() && it != "null" }?.let { finish = it }
                    val delta = c.optJSONObject("delta") ?: continue
                    val dContent = delta.optString("content", "")
                    if (dContent.isNotEmpty() && dContent != "null") {
                        content.append(dContent)
                        onDelta(dContent)
                    }
                    val dReason = delta.optString("reasoning_content", "")
                    if (dReason.isNotEmpty() && dReason != "null") {
                        reasoning.append(dReason)
                        onReasoning(dReason)
                    }
                    val tcs = delta.optJSONArray("tool_calls")
                    if (tcs != null) {
                        for (i in 0 until tcs.length()) {
                            val tc = tcs.getJSONObject(i)
                            val idx = tc.optInt("index", 0)
                            val acc = toolCalls.getOrPut(idx) { ToolAccum() }
                            tc.optString("id", "").takeIf { it.isNotEmpty() && it != "null" }?.let { acc.id = it }
                            val fn = tc.optJSONObject("function")
                            if (fn != null) {
                                fn.optString("name", "").takeIf { it.isNotEmpty() && it != "null" }?.let { acc.name = it }
                                fn.optString("arguments", "").takeIf { it.isNotEmpty() && it != "null" }?.let { acc.args.append(it) }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
            if (finish == "error") throw RuntimeException("模型返回错误")
            LlmResult(
                content = content.toString(),
                reasoning = reasoning.toString(),
                toolCalls = toolCalls.values.filter { it.name.isNotEmpty() }.map {
                    RawToolCall(
                        id = it.id.ifEmpty { "call_${System.nanoTime()}" },
                        name = it.name,
                        arguments = it.args.toString().ifEmpty { "{}" }
                    )
                },
                finishReason = finish
            )
        }
    }
}
