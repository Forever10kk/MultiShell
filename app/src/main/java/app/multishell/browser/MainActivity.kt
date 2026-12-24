package app.multishell.browser

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.light(0, 0),
            navigationBarStyle = androidx.activity.SystemBarStyle.light(0, 0)
        )
        val store = ProfileStore(this)
        val initial = runCatching { store.read() }.getOrNull()
        val supported = WebEngine.supported()
        if (initial != null && supported) WebEngine.cleanup(initial.profiles)

        setContent {
            MaterialTheme(colorScheme = ShellColors) {
                Surface(Modifier.fillMaxSize(), color = Paper) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                        if (initial == null) {
                            Text("无法读取本地配置。为保护现有环境，已停止写入。", Modifier.padding(24.dp))
                        } else {
                            MultiShell(initial, supported, store) {
                                Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Session(val id: String, val check: Boolean)

@Composable
private fun MultiShell(initial: Library, supported: Boolean, store: ProfileStore, message: (String) -> Unit) {
    var library by remember { mutableStateOf(initial) }
    var editor by remember { mutableStateOf<Profile?>(null) }
    var session by remember { mutableStateOf<Session?>(null) }
    fun update(new: Library) {
        store.write(new)
        library = new
    }

    val active = session
    if (active != null) {
        Browser(library.profiles.first { it.id == active.id }, active.check,
            save = { update(library.save(it)) }, leave = { session = null })
        return
    }
    Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
        val editing = editor
        if (editing != null) {
            Editor(editing, library, close = { editor = null }) {
                update(library.save(it))
                editor = null
            }
        } else {
            Dashboard(library, supported,
                launch = { profile, inspect ->
                    if (supported) {
                        update(library.copy(recent = profile.id))
                        session = Session(profile.id, inspect)
                    } else message("无法启动隔离环境，请更新系统 WebView。")
                },
                edit = { editor = it },
                remove = { profile, reset ->
                    if (reset) {
                        val fresh = profile.copy(id = UUID.randomUUID().toString())
                        update(Library(library.profiles.map { if (it.id == profile.id) fresh else it },
                            if (library.recent == profile.id) fresh.id else library.recent))
                    } else update(library.remove(profile.id))
                    if (!WebEngine.remove(profile.storageName)) {
                        message("旧环境已停用，下次应用进程重新启动时将重试清理数据。")
                    }
                })
        }
    }
}
