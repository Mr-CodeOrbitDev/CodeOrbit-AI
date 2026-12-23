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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.automirrored.filled.Send

private val accent = Color(0xFF3B82F6)
private val bg = Color(0xFFF3F6FB)
private val navy = Color(0xFF101A3A)
private val ink = Color(0xFF1F2937)
private val colors = lightColorScheme(primary = accent, onPrimary = Color.White, secondary = Color(0xFF60A5FA),
    background = bg, surface = Color.White, surfaceVariant = Color(0xFFE8EEF8))
private val mono = FontFamily.Monospace
private val titles = listOf("Chat", "Skills", "Memory", "Connect", "Settings")

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) { super.onCreate(state); enableEdgeToEdge(); setContent { MaterialTheme(colorScheme = colors) { App() } } }
}

@Composable
fun App(vm: ChatViewModel = viewModel()) {
    var tab by remember { mutableIntStateOf(0) }
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    vm.ask?.let { d ->
        AlertDialog({ vm.answer(false) }, title = { Text("Allow this action?") }, text = { Text(d, fontFamily = mono, fontSize = 13.sp) },
            confirmButton = { TextButton({ vm.answer(true) }) { Text("Allow") } }, dismissButton = { TextButton({ vm.answer(false) }) { Text("Deny") } })
    }
    Box(Modifier.fillMaxSize().background(bg).imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Header(tab, vm)
            Box(Modifier.weight(1f).padding(bottom = if (imeOpen) 0.dp else 104.dp)) {
                Crossfade(tab, Modifier.fillMaxSize(), label = "tab") { t ->
                    when (t) { 0 -> Chat(vm); 1 -> Skills(vm); 2 -> Memory(vm); 3 -> Connect(vm); else -> Settings(vm) }
                }
            }
        }
        if (!imeOpen) NavBar(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun Logo(size: Int, spin: Boolean) {
    val a by rememberInfiniteTransition(label = "o").animateFloat(0f, if (spin) 360f else 0f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "a")
    Image(painterResource(R.drawable.logo), "CodeOrbit", Modifier.size(size.dp).rotate(a))
}

@Composable
fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)).clickable(onClick = onClick), Alignment.Center) { Icon(icon, null, tint = Color.White) }
}

@Composable
fun Header(tab: Int, vm: ChatViewModel) {
    var menu by remember { mutableStateOf(false) }
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val hello = if (hour < 12) "Good morning" else if (hour < 17) "Good afternoon" else "Good evening"
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
        .background(Brush.verticalGradient(listOf(Color(0xFF7DB2FF), Color(0xFF4F8EF7)))).statusBarsPadding().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(navy), Alignment.Center) { Logo(34, vm.busy) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(if (tab == 0) hello else titles[tab], color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(if (tab == 0) vm.sessions.firstOrNull { it.first == vm.cur }?.second ?: "CodeOrbit" else "CodeOrbit", color = Color(0xFFE3EEFF), fontSize = 13.sp, maxLines = 1)
        }
        if (tab == 0) {
            Box {
                RoundIcon(Icons.Filled.Menu) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    vm.sessions.forEach { (id, t) ->
                        DropdownMenuItem({ Text(t, maxLines = 1) }, { vm.openChat(id); menu = false },
                            trailingIcon = { IconButton({ vm.deleteChat(id) }) { Icon(Icons.Filled.Delete, "Delete chat") } })
                    }
                }
            }
            Spacer(Modifier.width(8.dp)); RoundIcon(Icons.Filled.Add) { vm.newChat() }
        }
    }
}

@Composable
fun NavBar(tab: Int, onTab: (Int) -> Unit, modifier: Modifier) {
    val items = listOf("Chat" to Icons.Filled.Home, "Skills" to Icons.Filled.Build, "Memory" to Icons.Filled.Edit, "Connect" to Icons.Filled.Share, "Settings" to Icons.Filled.Settings)
    val dark = Color(0xFF0F1720)
    Row(modifier.navigationBarsPadding().padding(16.dp).clip(CircleShape).background(dark).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, (l, ic) ->
            val sel = tab == i
            Row(Modifier.clip(CircleShape).background(if (sel) Color.White else Color.Transparent).clickable { onTab(i) }
                .padding(horizontal = if (sel) 14.dp else 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(ic, l, tint = if (sel) dark else Color.White)
                AnimatedVisibility(sel) { Text(l, Modifier.padding(start = 6.dp), color = dark, fontWeight = FontWeight.Medium) }
            }
        }
    }
}

@Composable
fun Bubble(role: String, text: String, via: String, modifier: Modifier = Modifier) {
    if (role == "user") Box(modifier.fillMaxWidth(), Alignment.CenterEnd) {
        Surface(shape = RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp), color = Color(0xFF4DA6FF)) {
            SelectionContainer { Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), color = Color.White, fontSize = 16.sp) }
        }
    } else Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(navy), Alignment.Center) { Logo(26, false) }
        Spacer(Modifier.width(8.dp))
        Surface(Modifier.weight(1f, false), shape = RoundedCornerShape(4.dp, 20.dp, 20.dp, 20.dp),
            color = if (role == "error") Color(0xFFFDE8E8) else Color.White, shadowElevation = 1.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                SelectionContainer { Text(text, fontSize = 16.sp, color = if (role == "error") Color(0xFF9B1C1C) else ink) }
                if (via.isNotEmpty()) Text("via $via", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
fun Home(vm: ChatViewModel, modifier: Modifier) {
    val s by rememberInfiniteTransition(label = "orb").animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    val cards = listOf(
        Triple("Write\ncode", Icons.Filled.Edit, "Help me write code. Ask me what I want to build."),
        Triple("Debug\nan error", Icons.Filled.Warning, "Help me debug an error. Ask me for the error message and the code."),
        Triple("Review\nmy code", Icons.Filled.Search, "I want a code review. Ask me to paste the code."),
        Triple("Explain\na concept", Icons.Filled.Info, "Explain a programming concept simply. Ask me which one."))
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(20.dp))
        Text("How can I help\nyou today?", fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = ink)
        Box(Modifier.padding(vertical = 22.dp).size(110.dp).scale(s).background(Brush.radialGradient(listOf(Color(0xFFCDE6FF), Color(0xFF3B82F6), Color(0xFF1E40AF))), CircleShape))
        cards.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (t, ic, p) ->
                    Surface(Modifier.weight(1f).clickable { vm.send(p) }, shape = RoundedCornerShape(22.dp), color = Color.White, shadowElevation = 1.dp) {
                        Column(Modifier.padding(16.dp)) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFE6F0FF)), Alignment.Center) { Icon(ic, null, tint = accent) }
                            Spacer(Modifier.height(24.dp))
                            Text(t, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Chat(vm: ChatViewModel) {
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(vm.msgs.size) { if (vm.msgs.isNotEmpty()) list.animateScrollToItem(vm.msgs.lastIndex) }
    Column(Modifier.fillMaxSize()) {
        if (vm.msgs.isEmpty() && vm.live.isEmpty()) Home(vm, Modifier.weight(1f))
        else LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), list, contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(vm.msgs, key = { it.id }) { m -> Bubble(m.role, m.text, m.via, Modifier.animateItem()) }
        }
        if (vm.live.isNotEmpty()) Box(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) { Bubble("assistant", vm.live, "") }
        if (vm.busy && vm.live.isEmpty()) Text("Thinking...", Modifier.padding(start = 58.dp, bottom = 6.dp), color = Color.Gray, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Debug error" to "Debug this error: ", "Review code" to "Review this code: ", "Write README" to "Write a README for: ", "Explain" to "Explain simply: ").forEach { (l, t) ->
                Surface(Modifier.clickable { input = t }, shape = CircleShape, color = Color.White, shadowElevation = 1.dp) { Text(l, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), fontSize = 14.sp, color = ink) }
            }
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), shape = RoundedCornerShape(32.dp), color = Color.White, shadowElevation = 3.dp) {
            Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Ask CodeOrbit anything") }, maxLines = 5,
                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                Box(Modifier.size(46.dp).clip(CircleShape).background(accent).clickable(enabled = vm.busy || input.isNotBlank()) {
                    if (vm.busy) vm.stop() else { vm.send(input); input = "" }
                }, Alignment.Center) { Icon(if (vm.busy) Icons.Filled.Close else Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White) }
            }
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
