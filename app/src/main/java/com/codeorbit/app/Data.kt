package com.codeorbit.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Msg(val role: String, val text: String, val via: String = "", val id: Long = System.nanoTime())
data class Skill(val name: String, val body: String, val on: Boolean = true)
data class Provider(val id: String, val label: String, val base: String, val keyUrl: String)
data class McpCfg(val name: String, val url: String, val token: String, val on: Boolean = true)
class Tool(val name: String, val desc: String, val args: List<String>, val write: Boolean, val schema: JSONObject? = null, val run: (JSONObject) -> String)
class ApiErr(val code: Int, msg: String) : Exception(msg)

object Api {
    val providers = listOf(
        Provider("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "https://openrouter.ai/keys"),
        Provider("groq", "Groq", "https://api.groq.com/openai/v1", "https://console.groq.com/keys"),
        Provider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "https://aistudio.google.com/apikey"),
        Provider("cerebras", "Cerebras", "https://api.cerebras.ai/v1", "https://cloud.cerebras.ai"),
        Provider("mistral", "Mistral", "https://api.mistral.ai/v1", "https://console.mistral.ai/api-keys")
    )
    private val picked = mutableMapOf<String, String>()
    private val noTools = mutableSetOf<String>()
    private val skip = Regex("whisper|embed|guard|tts|image|vision|audio|safety|aqa|veo|imagen|moderation|ocr", RegexOption.IGNORE_CASE)
    private val like = Regex("flash|70b|gpt-oss|llama|mistral-(small|large)", RegexOption.IGNORE_CASE)

    fun http(method: String, url: String, headers: Map<String, String>, body: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 20000; c.readTimeout = 120000
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code >= 400) throw ApiErr(code, when (code) {
                401, 403 -> "Invalid API key"; 429 -> "Free limit reached"; else -> "Request failed ($code)" })
            return text
        } finally { c.disconnect() }
    }

    private fun call(p: Provider, key: String, path: String, body: JSONObject? = null) = JSONObject(
        http(if (body == null) "GET" else "POST", p.base + path,
            mapOf("Authorization" to "Bearer $key", "Content-Type" to "application/json"), body?.toString()))

    private fun model(p: Provider, key: String): String =
        if (p.id == "openrouter") "openrouter/free" else picked.getOrPut(p.id) {
            val d = call(p, key, "/models").getJSONArray("data")
            val ids = (0 until d.length()).map { d.getJSONObject(it).getString("id").removePrefix("models/") }.filter { !skip.containsMatchIn(it) }
            ids.firstOrNull { like.containsMatchIn(it) } ?: ids.first()
        }

    /** Tries each provider with a key in order. Limit, key or network errors move on to the next one. */
    fun chat(keys: Map<String, String>, hist: List<Msg>, system: String, tools: List<Tool>, ask: (String) -> Boolean, onText: (String) -> Unit = {}): Msg {
        val ps = providers.filter { !keys[it.id].isNullOrBlank() }
        if (ps.isEmpty()) error("Add at least one API key in Settings.")
        var last = "No connection. Try again."
        for (p in if (ps.size == 1) ps + ps else ps) {
            try { return Msg("assistant", run(p, keys[p.id]!!, hist, system, if (p.id in noTools) emptyList() else tools, ask, onText), p.label) }
            catch (e: ApiErr) { last = "${p.label}: ${e.message}" }
            catch (e: java.io.IOException) { last = "${p.label}: connection lost" }
        }
        error(last)
    }

    private fun stream(p: Provider, key: String, body: JSONObject, onText: (String) -> Unit): JSONObject {
        body.put("stream", true)
        val c = URL(p.base + "/chat/completions").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = 20000; c.readTimeout = 120000
            c.setRequestProperty("Authorization", "Bearer $key"); c.setRequestProperty("Content-Type", "application/json")
            c.doOutput = true; c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code >= 400) throw ApiErr(code, when (code) { 401, 403 -> "Invalid API key"; 429 -> "Free limit reached"; else -> "Request failed ($code)" })
            val text = StringBuilder(); val calls = sortedMapOf<Int, JSONObject>()
            c.inputStream.bufferedReader().forEachLine { line ->
                if (!line.startsWith("data:")) return@forEachLine
                val d = line.removePrefix("data:").trim(); if (d == "[DONE]" || d.isEmpty()) return@forEachLine
                val delta = JSONObject(d).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: return@forEachLine
                delta.optString("content").takeIf { it.isNotEmpty() && it != "null" }?.let { text.append(it); onText(text.toString()) }
                delta.optJSONArray("tool_calls")?.let { a ->
                    for (i in 0 until a.length()) {
                        val t = a.getJSONObject(i)
                        val c2 = calls.getOrPut(t.optInt("index", i)) { JSONObject().put("type", "function").put("id", "").put("function", JSONObject().put("name", "").put("arguments", "")) }
                        t.optString("id").takeIf { it.isNotEmpty() }?.let { c2.put("id", it) }
                        t.optJSONObject("function")?.let { f ->
                            val fn = c2.getJSONObject("function")
                            f.optString("name").takeIf { it.isNotEmpty() }?.let { fn.put("name", fn.getString("name") + it) }
                            f.optString("arguments").takeIf { it.isNotEmpty() }?.let { fn.put("arguments", fn.getString("arguments") + it) }
                        }
                    }
                }
            }
            calls.values.forEachIndexed { i, c3 -> if (c3.getString("id").isBlank()) c3.put("id", "call_$i") }
            val m = JSONObject().put("role", "assistant").put("content", text.toString())
            if (calls.isNotEmpty()) m.put("tool_calls", JSONArray(calls.values.toList()))
            return m
        } finally { c.disconnect() }
    }

    private fun run(p: Provider, key: String, hist: List<Msg>, system: String, tools: List<Tool>, ask: (String) -> Boolean, onText: (String) -> Unit): String {
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        hist.filter { it.role != "error" }.takeLast(20).forEach { msgs.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val specs = JSONArray()
        tools.forEach { t ->
            val props = JSONObject(); t.args.forEach { props.put(it, JSONObject().put("type", "string")) }
            specs.put(JSONObject().put("type", "function").put("function", JSONObject().put("name", t.name).put("description", t.desc)
                .put("parameters", t.schema ?: JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(t.args)))))
        }
        repeat(6) {
            val body = JSONObject().put("model", model(p, key)).put("messages", msgs)
            if (tools.isNotEmpty()) body.put("tools", specs)
            val m = try { stream(p, key, body, onText) }
            catch (e: ApiErr) { if (e.code == 400 && tools.isNotEmpty()) { noTools += p.id; return run(p, key, hist, system, emptyList(), ask, onText) } else throw e }
            val calls = m.optJSONArray("tool_calls")
            if (calls == null || calls.length() == 0) return m.optString("content")
            msgs.put(m)
            for (i in 0 until calls.length()) {
                val c = calls.getJSONObject(i); val f = c.getJSONObject("function"); val t = tools.find { it.name == f.getString("name") }
                val out = if (t == null) "Unknown tool" else try {
                    val a = JSONObject(f.optString("arguments").ifBlank { "{}" })
                    if (t.write && !ask("${t.name}\n${a.toString().take(400)}")) "Denied by the user." else t.run(a)
                } catch (e: Exception) { "Error: ${e.message}" }
                msgs.put(JSONObject().put("role", "tool").put("tool_call_id", c.getString("id")).put("content", out.take(12000)))
            }
        }
        return "Stopped after too many tool steps."
    }
}

/** Remote MCP server over HTTPS (Streamable HTTP). Bearer token optional. */
class McpServer(private val url: String, private val token: String) {
    private var sid: String? = null
    private var n = 0
    private fun rpc(method: String, params: JSONObject = JSONObject(), notify: Boolean = false): JSONObject? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = 20000; c.readTimeout = 60000
            c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Accept", "application/json, text/event-stream")
            if (token.isNotBlank()) c.setRequestProperty("Authorization", "Bearer $token")
            sid?.let { c.setRequestProperty("Mcp-Session-Id", it) }
            val b = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params)
            if (!notify) b.put("id", ++n)
            c.doOutput = true; c.outputStream.use { it.write(b.toString().toByteArray()) }
            if (c.responseCode >= 400) throw ApiErr(c.responseCode, "MCP error ${c.responseCode}")
            c.getHeaderField("Mcp-Session-Id")?.let { sid = it }
            if (notify) return null
            val txt = c.inputStream.bufferedReader().readText()
            val json = if (txt.trimStart().startsWith("{")) txt else txt.lines().filter { it.startsWith("data:") }.map { it.removePrefix("data:").trim() }.lastOrNull { it.startsWith("{") } ?: error("Empty MCP reply")
            val r = JSONObject(json); r.optJSONObject("error")?.let { error(it.optString("message")) }
            return r.optJSONObject("result")
        } finally { c.disconnect() }
    }

    fun tools(): List<Tool> {
        rpc("initialize", JSONObject().put("protocolVersion", "2025-03-26").put("capabilities", JSONObject()).put("clientInfo", JSONObject().put("name", "CodeOrbit").put("version", "1.3")))
        rpc("notifications/initialized", notify = true)
        val a = rpc("tools/list")!!.getJSONArray("tools")
        return (0 until a.length()).map { a.getJSONObject(it) }.map { t ->
            val schema = t.optJSONObject("inputSchema")?.also { it.remove("\$schema") }
            Tool("mcp_" + t.getString("name"), t.optString("description"), emptyList(), true, schema) { args ->
                val res = rpc("tools/call", JSONObject().put("name", t.getString("name")).put("arguments", args))!!
                val parts = res.optJSONArray("content")
                if (parts == null) res.toString() else (0 until parts.length()).joinToString("\n") { parts.getJSONObject(it).optString("text") }
            }
        }
    }
}
