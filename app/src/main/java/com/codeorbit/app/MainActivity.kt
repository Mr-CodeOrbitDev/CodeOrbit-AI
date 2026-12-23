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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

private val colors = darkColorScheme(
    primary = Color(0xFF6FE7DD), onPrimary = Color(0xFF062B28), secondary = Color(0xFFFFC857),
    background = Color(0xFF0B1230), surface = Color(0xFF101A3A), surfaceVariant = Color(0xFF1C2852)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = colors) { App() } }
    }
}

@Composable
fun App(vm: ChatViewModel = viewModel()) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Chat" to Icons.Filled.Home, "Skills" to Icons.Filled.Build, "Settings" to Icons.Filled.Settings)
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = { TopAppBar(title = { Text("CodeOrbit") }, navigationIcon = { Logo(44, false) }) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(label) })
                }
            }
        }
    ) { pad ->
        Crossfade(tab, Modifier.padding(pad).fillMaxSize(), label = "tab") {
            when (it) { 0 -> Chat(vm); 1 -> Skills(vm); else -> Settings(vm) }
        }
    }
}

@Composable
fun Logo(size: Int, spin: Boolean) {
    val angle by rememberInfiniteTransition(label = "orbit").animateFloat(
        0f, if (spin) 360f else 0f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "angle"
    )
    Image(painterResource(R.drawable.logo), "CodeOrbit", Modifier.size(size.dp).rotate(angle))
}

@Composable
fun Chat(vm: ChatViewModel) {
    var input by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(vm.msgs.size) { if (vm.msgs.isNotEmpty()) list.animateScrollToItem(vm.msgs.lastIndex) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Box {
            AssistChip({ menu = true }, { Text(vm.model.name) })
            DropdownMenu(menu, { menu = false }) {
                vm.models.forEach { m -> DropdownMenuItem({ Text(m.name) }, { vm.model = m; menu = false }) }
            }
        }
        if (vm.msgs.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
            Logo(160, false)
            Text("What are we building today?", style = MaterialTheme.typography.titleLarge)
        } else LazyColumn(Modifier.weight(1f), list, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(vm.msgs, key = { it.id }) { m ->
                val mine = m.role == "user"
                Box(Modifier.animateItem().fillMaxWidth(), if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Surface(
                        Modifier.fillMaxWidth(if (mine) 0.85f else 1f), RoundedCornerShape(16.dp),
                        color = when (m.role) {
                            "user" -> MaterialTheme.colorScheme.surfaceVariant
                            "error" -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surface
                        }
                    ) { SelectionContainer { Text(m.text, Modifier.padding(14.dp)) } }
                }
            }
        }
        if (vm.busy) Logo(40, true)
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Ask anything") }, maxLines = 5)
            IconButton({ vm.send(input); input = "" }, enabled = !vm.busy && input.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, "Send")
            }
        }
    }
}

@Composable
fun Skills(vm: ChatViewModel) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::import) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ pick.launch(arrayOf("*/*")) }) { Text("Import skill file") }
        Text(vm.notice.ifEmpty { "Import .md or .txt files. Enabled skills guide every reply." })
        LazyColumn {
            items(vm.skills) { s ->
                ListItem(
                    headlineContent = { Text(s.name) },
                    leadingContent = { Switch(s.on, { vm.toggle(s) }) },
                    trailingContent = { IconButton({ vm.remove(s) }) { Icon(Icons.Filled.Delete, "Delete") } }
                )
            }
        }
    }
}

@Composable
fun Settings(vm: ChatViewModel) {
    var key by remember { mutableStateOf(vm.key) }
    var saved by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(key, { key = it; saved = false }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("OpenRouter API key") }, visualTransformation = PasswordVisualTransformation())
        Button({ vm.updateKey(key); saved = true }) { Text(if (saved) "Saved" else "Save key") }
        OutlinedButton({ vm.clear() }) { Text("Clear chat history") }
        Text("Create a free key at openrouter.ai/keys. Models are provided through OpenRouter.")
    }
}
