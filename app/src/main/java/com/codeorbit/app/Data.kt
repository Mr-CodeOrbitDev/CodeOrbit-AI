package com.codeorbit.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Msg(val role: String, val text: String, val via: String = "", val id: Long = System.nanoTime())
data class Skill(val name: String, val body: String, val on: Boolean = true)
data class Provider(val id: String, val label: String, val base: String, val keyUrl: String)
class Tool(val name: String, val desc: String, val args: List<String>, val write: Boolean, val run: (JSONObject) -> String)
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
    fun chat(keys: Map<String, String>, hist: List<Msg>, system: String, tools: List<Tool>, ask: (String) -> Boolean): Msg {
        val ps = providers.filter { !keys[it.id].isNullOrBlank() }
        if (ps.isEmpty()) error("Add at least one API key in Settings.")
        var last = "No connection. Try again."
        for (p in if (ps.size == 1) ps + ps else ps) {
            try { return Msg("assistant", run(p, keys[p.id]!!, hist, system, if (p.id in noTools) emptyList() else tools, ask), p.label) }
            catch (e: ApiErr) { last = "${p.label}: ${e.message}" }
            catch (e: java.io.IOException) { last = "${p.label}: connection lost" }
        }
        error(last)
    }

    private fun run(p: Provider, key: String, hist: List<Msg>, system: String, tools: List<Tool>, ask: (String) -> Boolean): String {
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        hist.filter { it.role != "error" }.takeLast(20).forEach { msgs.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val specs = JSONArray()
        tools.forEach { t ->
            val props = JSONObject(); t.args.forEach { props.put(it, JSONObject().put("type", "string")) }
            specs.put(JSONObject().put("type", "function").put("function", JSONObject().put("name", t.name).put("description", t.desc)
                .put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(t.args)))))
        }
        repeat(6) {
            val body = JSONObject().put("model", model(p, key)).put("messages", msgs)
            if (tools.isNotEmpty()) body.put("tools", specs)
            val m = try { call(p, key, "/chat/completions", body).getJSONArray("choices").getJSONObject(0).getJSONObject("message") }
            catch (e: ApiErr) { if (e.code == 400 && tools.isNotEmpty()) { noTools += p.id; return run(p, key, hist, system, emptyList(), ask) } else throw e }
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
