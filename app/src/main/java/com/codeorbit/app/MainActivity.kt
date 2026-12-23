@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.codeorbit.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

private val accent = Color(0xFFD97757)
private val colors = darkColorScheme(primary = accent, onPrimary = Color(0xFF1A1918), secondary = Color(0xFF6FE7DD),
    background = Color(0xFF1A1918), surface = Color(0xFF1A1918), surfaceVariant = Color(0xFF2E2B29))
private val mono = FontFamily.Monospace

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) { super.onCreate(state); enableEdgeToEdge(); setContent { MaterialTheme(colorScheme = colors) { App() } } }
}

@Composable
fun App(vm: ChatViewModel = viewModel()) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Chat" to Icons.Filled.Home, "Skills" to Icons.Filled.Build, "Memory" to Icons.Filled.Edit,
        "Connect" to Icons.Filled.Share, "Settings" to Icons.Filled.Settings)
    vm.ask?.let { d ->
        AlertDialog({ vm.answer(false) }, title = { Text("Allow this action?") }, text = { Text(d, fontFamily = mono, fontSize = 13.sp) },
            confirmButton = { TextButton({ vm.answer(true) }) { Text("Allow") } }, dismissButton = { TextButton({ vm.answer(false) }) { Text("Deny") } })
    }
    Scaffold(Modifier.imePadding(),
        topBar = { TopAppBar(title = { Text("CodeOrbit", fontFamily = mono) }, navigationIcon = { Logo(40, false) }) },
        bottomBar = { NavigationBar { tabs.forEachIndexed { i, (l, ic) -> NavigationBarItem(tab == i, { tab = i }, { Icon(ic, null) }, label = { Text(l, fontSize = 11.sp) }) } } }
    ) { pad ->
        Crossfade(tab, Modifier.padding(pad).fillMaxSize(), label = "tab") {
            when (it) { 0 -> Chat(vm); 1 -> Skills(vm); 2 -> Memory(vm); 3 -> Connect(vm); else -> Settings(vm) }
        }
    }
}

@Composable
fun Logo(size: Int, spin: Boolean) {
    val a by rememberInfiniteTransition(label = "o").animateFloat(0f, if (spin) 360f else 0f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "a")
    Image(painterResource(R.drawable.logo), "CodeOrbit", Modifier.size(size.dp).rotate(a))
}

@Composable
fun Chat(vm: ChatViewModel) {
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(vm.msgs.size) { if (vm.msgs.isNotEmpty()) list.animateScrollToItem(vm.msgs.lastIndex) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                TextButton({ menu = true }) { Text(vm.sessions.firstOrNull { it.first == vm.cur }?.second ?: "Chat", fontFamily = mono, maxLines = 1) }
                DropdownMenu(menu, { menu = false }) {
                    vm.sessions.forEach { (id, t) ->
                        DropdownMenuItem({ Text(t, maxLines = 1) }, { vm.openChat(id); menu = false },
                            trailingIcon = { IconButton({ vm.deleteChat(id) }) { Icon(Icons.Filled.Delete, "Delete chat") } })
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton({ vm.newChat() }) { Icon(Icons.Filled.Add, "New chat") }
        }
        if (vm.msgs.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center) {
            Logo(96, false)
            Text("Welcome to CodeOrbit", fontFamily = mono, fontSize = 20.sp)
            Text("\nTips\n› /help shows commands\n› Add keys in Settings (auto-switch on limits)\n› Connect GitHub or a folder in Connect\n› Keep notes in Memory\n› Import skills as a .zip in Skills", fontFamily = mono, fontSize = 13.sp, color = Color.Gray)
        } else LazyColumn(Modifier.weight(1f), list, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(vm.msgs, key = { it.id }) { m ->
                val (mark, col) = when (m.role) { "user" -> "›" to accent; "error" -> "!" to MaterialTheme.colorScheme.error; else -> "●" to Color(0xFFE8E3DD) }
                Row(Modifier.animateItem().fillMaxWidth()) {
                    Text(mark, color = col, fontFamily = mono, modifier = Modifier.width(22.dp))
                    SelectionContainer { Text(m.text + if (m.via.isNotEmpty()) "\n\n· via ${m.via}" else "", fontFamily = mono, fontSize = 14.sp, color = if (m.role == "user") accent else Color.Unspecified) }
                }
            }
        }
        if (vm.live.isNotEmpty()) Row(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
            Text("●", fontFamily = mono, modifier = Modifier.width(22.dp)); Text(vm.live, fontFamily = mono, fontSize = 14.sp)
        }
        if (vm.busy) Row(verticalAlignment = Alignment.CenterVertically) { Logo(32, true); Text(" Thinking...", fontFamily = mono, fontSize = 13.sp, color = Color.Gray) }
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("› Ask anything or type /help", fontFamily = mono) }, maxLines = 5, textStyle = androidx.compose.ui.text.TextStyle(fontFamily = mono))
            if (vm.busy) IconButton({ vm.stop() }) { Icon(Icons.Filled.Close, "Stop", tint = accent) }
            else IconButton({ vm.send(input); input = "" }, enabled = input.isNotBlank()) { Icon(Icons.Filled.PlayArrow, "Send", tint = accent) }
        }
    }
}

@Composable
fun Skills(vm: ChatViewModel) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ pick.launch(arrayOf("*/*")) }) { Text("Import skills (.zip, .md, .txt)") }
        Text(vm.notice.ifEmpty { "Import a .zip pack or single files. With more than 3 skills on, CodeOrbit picks the 3 most relevant for each question." })
        LazyColumn { items(vm.skills) { s -> ListItem({ Text(s.name) }, leadingContent = { Switch(s.on, { vm.toggle(s) }) }, trailingContent = { IconButton({ vm.remove(s) }) { Icon(Icons.Filled.Delete, "Delete") } }) } }
    }
}

@Composable
fun Memory(vm: ChatViewModel) {
    var t by remember { mutableStateOf(vm.memory) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Memory: notes the AI sees in every chat (your name, stack, coding style).")
        OutlinedTextField(t, { t = it; vm.updateMemory(it) }, Modifier.fillMaxWidth().weight(1f), textStyle = androidx.compose.ui.text.TextStyle(fontFamily = mono))
    }
}

@Composable
fun Connect(vm: ChatViewModel) {
    var tok by remember { mutableStateOf(vm.ghToken) }
    var mu by remember { mutableStateOf("") }; var mt by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.setFolder(it) }
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Connectors let the AI read and write. Every write asks for your approval.")
        Text("GitHub", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(tok, { tok = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Personal access token") }, visualTransformation = PasswordVisualTransformation())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(vm.ghOn, { vm.setGh(tok, it) }); Spacer(Modifier.width(8.dp)); Text("Enabled")
            Spacer(Modifier.weight(1f)); TextButton({ uri.openUri("https://github.com/settings/personal-access-tokens/new") }) { Text("Get token") }
        }
        Text("Phone folder", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button({ pick.launch(null) }) { Text(if (vm.folder.isEmpty()) "Choose folder" else "Change folder") }
            Spacer(Modifier.width(12.dp)); Switch(vm.folderOn, { vm.toggleFolder() }, enabled = vm.folder.isNotEmpty())
        }
        Text("MCP servers (remote, https)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(mu, { mu = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Server URL") })
        OutlinedTextField(mt, { mt = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Token (optional)") }, visualTransformation = PasswordVisualTransformation())
        Button({ vm.addMcp(mu, mt); mu = ""; mt = "" }, enabled = mu.startsWith("https://")) { Text("Add server") }
        vm.mcp.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(s.on, { vm.toggleMcp(s) }); Spacer(Modifier.width(8.dp)); Text(s.name, Modifier.weight(1f))
                IconButton({ vm.removeMcp(s) }) { Icon(Icons.Filled.Delete, "Remove") }
            }
        }
        Text("Models without tool support still chat normally, but cannot use connectors.", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun Settings(vm: ChatViewModel) {
    val uri = LocalUriHandler.current
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Providers are tried top to bottom. When one hits its free limit, CodeOrbit switches to the next.")
        Api.providers.forEach { p ->
            var k by remember { mutableStateOf(vm.keys[p.id].orEmpty()) }
            OutlinedTextField(k, { k = it; vm.setKey(p.id, it) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("${p.label} key") },
                visualTransformation = PasswordVisualTransformation(), trailingIcon = { TextButton({ uri.openUri(p.keyUrl) }) { Text("Get key") } })
        }
        OutlinedButton({ vm.send("/clear") }) { Text("Clear chat history") }
        Text("Keys stay on this device. Messages go to the providers you add.", color = Color.Gray, fontSize = 12.sp)
    }
}
