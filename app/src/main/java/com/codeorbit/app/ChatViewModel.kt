package com.codeorbit.app

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.runtime.*
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app
    private val prefs = app.getSharedPreferences("orbit", 0)
    val keys = mutableStateMapOf<String, String>().apply { Api.providers.forEach { put(it.id, prefs.getString("key_${it.id}", "")!!) } }
    var cur by mutableStateOf(prefs.getString("cur", "main")!!); private set
    var sessions by mutableStateOf(load("sessions") { it.getString("id") to it.getString("t") }.ifEmpty { listOf("main" to "New chat") }); private set
    var msgs by mutableStateOf(loadMsgs(cur)); private set
    var skills by mutableStateOf(load("skills") { Skill(it.getString("a"), it.getString("b"), it.getBoolean("on")) }); private set
    var memory by mutableStateOf(prefs.getString("memory", "")!!); private set
    var ghToken by mutableStateOf(prefs.getString("gh", "")!!); private set
    var ghOn by mutableStateOf(prefs.getBoolean("ghOn", false)); private set
    var folder by mutableStateOf(prefs.getString("folder", "")!!); private set
    var folderOn by mutableStateOf(prefs.getBoolean("folderOn", false)); private set
    var mcp by mutableStateOf(load("mcp") { McpCfg(it.getString("n"), it.getString("u"), it.getString("t"), it.getBoolean("on")) }); private set
    var live by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var notice by mutableStateOf(""); private set
    var ask by mutableStateOf<String?>(null); private set
    private var gate: CompletableDeferred<Boolean>? = null

    private fun <T> load(name: String, map: (JSONObject) -> T): List<T> {
        val a = JSONArray(prefs.getString(name, "[]")); return (0 until a.length()).map { map(a.getJSONObject(it)) }
    }
    private fun save() {
        val sj = JSONArray(); sessions.forEach { sj.put(JSONObject().put("id", it.first).put("t", it.second)) }
        val mj = JSONArray(); mcp.forEach { mj.put(JSONObject().put("n", it.name).put("u", it.url).put("t", it.token).put("on", it.on)) }
        val m = JSONArray(); msgs.takeLast(100).forEach { m.put(JSONObject().put("a", it.role).put("b", it.text)) }
        val s = JSONArray(); skills.forEach { s.put(JSONObject().put("a", it.name).put("b", it.body).put("on", it.on)) }
        prefs.edit().putString(if (cur == "main") "msgs" else "s_$cur", m.toString()).putString("cur", cur).putString("sessions", sj.toString()).putString("mcp", mj.toString()).putString("skills", s.toString()).putString("memory", memory)
            .putString("gh", ghToken).putBoolean("ghOn", ghOn).putString("folder", folder).putBoolean("folderOn", folderOn)
            .also { e -> keys.forEach { (k, v) -> e.putString("key_$k", v) } }.apply()
    }
    fun setKey(id: String, v: String) { keys[id] = v.trim(); save() }
    fun updateMemory(v: String) { memory = v; save() }
    fun setGh(t: String, on: Boolean) { ghToken = t.trim(); ghOn = on; save() }
    fun setFolder(uri: Uri?) {
        if (uri != null) { ctx.contentResolver.takePersistableUriPermission(uri, 3); folder = uri.toString() }
        folderOn = folder.isNotEmpty(); save()
    }
    fun toggleFolder() { folderOn = !folderOn; save() }
    fun toggle(s: Skill) { skills = skills.map { if (it == s) s.copy(on = !s.on) else it }; save() }
    fun remove(s: Skill) { skills = skills - s; save() }
    private fun loadMsgs(id: String) = load(if (id == "main") "msgs" else "s_$id") { Msg(it.getString("a"), it.getString("b")) }
    fun newChat() {
        if (busy || msgs.isEmpty()) return
        save(); cur = java.util.UUID.randomUUID().toString().take(8)
        sessions = listOf(cur to "New chat") + sessions; msgs = emptyList(); save()
    }
    fun openChat(id: String) { if (busy || id == cur) return; save(); cur = id; msgs = loadMsgs(id); save() }
    fun deleteChat(id: String) {
        if (busy) return
        prefs.edit().remove(if (id == "main") "msgs" else "s_$id").apply()
        sessions = sessions.filter { it.first != id }.ifEmpty { listOf(java.util.UUID.randomUUID().toString().take(8) to "New chat") }
        if (id == cur) { cur = sessions.first().first; msgs = loadMsgs(cur) }
        save()
    }
    fun addMcp(url: String, token: String) {
        val u = url.trim(); if (!u.startsWith("https://")) return
        mcp = mcp + McpCfg(Uri.parse(u).host ?: u, u, token.trim()); save()
    }
    fun toggleMcp(s: McpCfg) { mcp = mcp.map { if (it == s) s.copy(on = !s.on) else it }; save() }
    fun removeMcp(s: McpCfg) { mcp = mcp - s; mcpCache.remove(s.url); save() }
    private val mcpCache = mutableMapOf<String, List<Tool>>()
    private fun mcpTools(): List<Tool> = mcp.filter { it.on }.flatMap { s ->
        mcpCache[s.url] ?: runCatching { McpServer(s.url, s.token).tools() }.onSuccess { mcpCache[s.url] = it }.getOrDefault(emptyList())
    }
    fun answer(ok: Boolean) { gate?.complete(ok) }

    private fun readCapped(i: java.io.InputStream): String {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192); var total = 0
        while (total < 200_000) { val r = i.read(buf); if (r <= 0) break; out.write(buf, 0, r); total += r }
        return out.toString("UTF-8")
    }

    fun import(uris: List<Uri>) {
        val found = mutableListOf<Skill>(); var err = ""
        uris.forEach { uri ->
            runCatching {
                val name = ctx.contentResolver.query(uri, null, null, null, null)!!.use { it.moveToFirst(); it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) }
                ctx.contentResolver.openInputStream(uri)!!.use { ins ->
                    if (name.endsWith(".zip", true)) {
                        val z = java.util.zip.ZipInputStream(ins); var e = z.nextEntry; var n = 0
                        while (e != null && n++ < 300) {
                            val en = e.name
                            if (!e.isDirectory && !en.contains("..") && (en.endsWith(".md", true) || en.endsWith(".txt", true))) {
                                val body = readCapped(z)
                                if (body.isNotBlank() && body.length <= 24000) found += Skill(en, body)
                            }
                            e = z.nextEntry
                        }
                    } else {
                        require(name.endsWith(".md", true) || name.endsWith(".txt", true)) { "Choose a .zip, .md or .txt file." }
                        val body = readCapped(ins); require(body.length <= 24000) { "$name is too large (24,000 characters max)." }
                        found += Skill(name, body)
                    }
                }
            }.onFailure { err = it.message ?: "Could not read that file." }
        }
        skills = skills.filter { s -> found.none { it.name == s.name } } + found; save()
        notice = if (found.isNotEmpty()) "Imported ${found.size} skill(s)" else err.ifEmpty { "No .md or .txt skills found." }
    }

    private fun pickSkills(q: String): List<Skill> {
        val on = skills.filter { it.on }; if (on.size <= 3) return on
        val words = q.lowercase().split(Regex("\\W+")).filter { it.length > 2 }.toSet()
        return on.sortedByDescending { s -> val t = (s.name + " " + s.body.take(600)).lowercase(); words.count { it in t } }.take(3)
    }

    private var job: Job? = null
    fun stop() { job?.cancel(); gate?.complete(false); busy = false; live = "" }

    private suspend fun approve(desc: String): Boolean {
        val d = CompletableDeferred<Boolean>(); gate = d; ask = desc
        return d.await().also { ask = null }
    }

    private fun gh(method: String, path: String, body: JSONObject? = null) = Api.http(method, "https://api.github.com$path",
        mapOf("Authorization" to "Bearer $ghToken", "Accept" to "application/vnd.github+json", "Content-Type" to "application/json"), body?.toString())

    private fun tools(): List<Tool> {
        val t = mutableListOf<Tool>()
        t += Tool("web_fetch", "Fetch a web page (https only) and return its text.", listOf("url"), false) {
            val u = it.getString("url"); require(u.startsWith("https://")) { "https only" }
            Api.http("GET", u, mapOf("User-Agent" to "CodeOrbit")).replace(Regex("<script[\\s\\S]*?</script>|<style[\\s\\S]*?</style>|<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ").take(8000)
        }
        if (ghOn && ghToken.isNotBlank()) {
            t += Tool("github_list_repos", "List the user's GitHub repositories.", emptyList(), false) {
                val a = JSONArray(gh("GET", "/user/repos?per_page=50&sort=updated")); (0 until a.length()).joinToString("\n") { a.getJSONObject(it).getString("full_name") }
            }
            t += Tool("github_read_file", "Read a file or list a folder in a repo. repo is owner/name.", listOf("repo", "path"), false) {
                val r = gh("GET", "/repos/${it.getString("repo")}/contents/${it.getString("path")}")
                if (r.trimStart().startsWith("[")) JSONArray(r).let { a -> (0 until a.length()).joinToString("\n") { i -> a.getJSONObject(i).getString("name") } }
                else String(Base64.decode(JSONObject(r).getString("content"), Base64.DEFAULT))
            }
            t += Tool("github_write_file", "Create or update a file in a repo with a commit.", listOf("repo", "path", "content", "message"), true) {
                val url = "/repos/${it.getString("repo")}/contents/${it.getString("path")}"
                val sha = runCatching { JSONObject(gh("GET", url)).getString("sha") }.getOrNull()
                val b = JSONObject().put("message", it.getString("message")).put("content", Base64.encodeToString(it.getString("content").toByteArray(), Base64.NO_WRAP))
                if (sha != null) b.put("sha", sha)
                gh("PUT", url, b); "Committed ${it.getString("path")}"
            }
        }
        if (folderOn && folder.isNotEmpty()) {
            val dir = { DocumentFile.fromTreeUri(ctx, Uri.parse(folder))!! }
            t += Tool("files_list", "List files in the folder the user shared.", emptyList(), false) { dir().listFiles().joinToString("\n") { f -> f.name.orEmpty() } }
            t += Tool("files_read", "Read a text file from the shared folder.", listOf("name"), false) {
                ctx.contentResolver.openInputStream(dir().findFile(it.getString("name"))!!.uri)!!.bufferedReader().use { r -> r.readText() }
            }
            t += Tool("files_write", "Create or overwrite a text file in the shared folder.", listOf("name", "content"), true) {
                val n = it.getString("name"); val f = dir().findFile(n) ?: dir().createFile("application/octet-stream", n)!!
                ctx.contentResolver.openOutputStream(f.uri, "wt")!!.use { o -> o.write(it.getString("content").toByteArray()) }; "Saved $n"
            }
        }
        return t
    }

    fun send(text: String) {
        val q = text.trim()
        if (busy || q.isEmpty()) return
        when (q) {
            "/clear" -> { msgs = emptyList(); save(); return }
            "/help" -> { msgs = msgs + Msg("assistant", "Commands: /clear, /help\nMemory: notes the AI always sees.\nConnectors: let the AI read and write GitHub or a folder. Writes ask for your approval."); return }
        }
        msgs = msgs + Msg("user", q); busy = true
        sessions = sessions.map { if (it.first == cur && it.second == "New chat") it.first to q.take(28) else it }
        val hist = msgs; val k = keys.toMap(); val tl = tools()
        val system = "You are CodeOrbit, a careful coding assistant. Be concise. Use tools only when needed." +
            (if (memory.isNotBlank()) "\n\n# Memory\n$memory" else "") +
            pickSkills(q).joinToString("") { "\n\n## Skill: ${it.name}\n${it.body}" }.take(24000)
        job = viewModelScope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { Api.chat(k, hist, system, tl + mcpTools(), { d -> runBlocking { approve(d) } }, { live = it }) } }
                .getOrElse { Msg("error", it.message ?: "No connection. Try again.") }
            if (!isActive) return@launch
            live = ""
            msgs = msgs + r; busy = false; save()
        }
    }
}
