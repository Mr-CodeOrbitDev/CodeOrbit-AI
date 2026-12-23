package com.codeorbit.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Msg(val role: String, val text: String, val id: Long = System.nanoTime())
data class Skill(val name: String, val body: String, val on: Boolean = true)
data class Model(val name: String, val id: String)

object Api {
    private const val BASE = "https://openrouter.ai/api/v1"
    private val names = listOf("Nova", "Pulsar", "Comet", "Quasar", "Nebula", "Vega", "Lyra", "Titan", "Halo", "Zenith")
    val auto = Model("Orbit Auto", "openrouter/free")

    private fun call(path: String, key: String, body: JSONObject? = null): JSONObject {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 20000
            c.readTimeout = 120000
            if (key.isNotBlank()) c.setRequestProperty("Authorization", "Bearer $key")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            check(code < 400) {
                when (code) {
                    401 -> "Invalid API key. Check it in Settings."
                    429 -> "Free limit reached. Wait a while, then try again."
                    else -> "Request failed ($code). Try another model."
                }
            }
            return JSONObject(text)
        } finally { c.disconnect() }
    }

    /** Free models are fetched live, so the list never goes stale. */
    fun models(): List<Model> {
        val data = call("/models", "").getJSONArray("data")
        val ids = (0 until data.length()).map { data.getJSONObject(it).getString("id") }
            .filter { it.endsWith(":free") }.sorted()
        return listOf(auto) + ids.mapIndexed { i, id ->
            Model("Orbit " + names[i % names.size] + if (i >= names.size) " ${i / names.size + 1}" else "", id)
        }
    }

    fun chat(key: String, model: Model, history: List<Msg>, skills: List<Skill>): String {
        var system = "You are ${model.name}, a careful coding assistant inside the CodeOrbit app."
        val extra = skills.filter { it.on }.joinToString("\n\n") { "## Skill: ${it.name}\n${it.body}" }
        if (extra.isNotEmpty()) system += "\nFollow these skills when relevant:\n" + extra.take(24000)
        val arr = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        history.filter { it.role != "error" }.takeLast(20).forEach {
            arr.put(JSONObject().put("role", it.role).put("content", it.text))
        }
        val res = call("/chat/completions", key, JSONObject().put("model", model.id).put("messages", arr))
        return res.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }
}
