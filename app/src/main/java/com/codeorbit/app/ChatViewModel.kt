package com.codeorbit.app

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("orbit", 0)
    var key by mutableStateOf(prefs.getString("key", "")!!)
        private set
    var msgs by mutableStateOf(load("msgs") { Msg(it.getString("a"), it.getString("b")) })
        private set
    var skills by mutableStateOf(load("skills") { Skill(it.getString("a"), it.getString("b"), it.getBoolean("on")) })
        private set
    var models by mutableStateOf(listOf(Api.auto))
        private set
    var model by mutableStateOf(Api.auto)
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf("")
        private set

    init {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { Api.models() } }.onSuccess { models = it }
        }
    }

    private fun <T> load(name: String, map: (JSONObject) -> T): List<T> {
        val a = JSONArray(prefs.getString(name, "[]"))
        return (0 until a.length()).map { map(a.getJSONObject(it)) }
    }

    private fun save() {
        val m = JSONArray(); msgs.takeLast(100).forEach { m.put(JSONObject().put("a", it.role).put("b", it.text)) }
        val s = JSONArray(); skills.forEach { s.put(JSONObject().put("a", it.name).put("b", it.body).put("on", it.on)) }
        prefs.edit().putString("msgs", m.toString()).putString("skills", s.toString()).putString("key", key).apply()
    }

    fun updateKey(v: String) { key = v.trim(); save() }
    fun clear() { msgs = emptyList(); save() }
    fun toggle(s: Skill) { skills = skills.map { if (it == s) s.copy(on = !s.on) else it }; save() }
    fun remove(s: Skill) { skills = skills - s; save() }

    fun import(uri: Uri) {
        val cr = getApplication<Application>().contentResolver
        runCatching {
            val name = cr.query(uri, null, null, null, null)!!.use {
                it.moveToFirst(); it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
            }
            require(name.endsWith(".md", true) || name.endsWith(".txt", true)) { "Choose a .md or .txt file." }
            val body = cr.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            require(body.length <= 24000) { "Skill is too large (24,000 characters max)." }
            skills = skills + Skill(name, body); save()
            notice = "Imported $name"
        }.onFailure { notice = it.message ?: "Could not read that file." }
    }

    fun send(text: String) {
        if (busy || text.isBlank()) return
        msgs = msgs + Msg("user", text.trim())
        if (key.isBlank()) { msgs = msgs + Msg("error", "Add your free OpenRouter API key in Settings."); return }
        busy = true
        val history = msgs; val m = model; val s = skills; val k = key
        viewModelScope.launch {
            val reply = runCatching { withContext(Dispatchers.IO) { Api.chat(k, m, history, s) } }
                .fold({ Msg("assistant", it) }, { Msg("error", it.message ?: "No connection. Try again.") })
            msgs = msgs + reply
            busy = false
            save()
        }
    }
}
