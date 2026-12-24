package app.multishell.browser

import androidx.core.content.edit
import android.os.Bundle
import android.content.Intent
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONObject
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
        val preferences = getSharedPreferences("interface", MODE_PRIVATE)
        if (initial != null && supported) WebEngine.cleanup(initial.profiles)

        setContent {
            MaterialTheme(colorScheme = ShellColors) {
                Surface(Modifier.fillMaxSize(), color = Paper) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                        if (initial == null) {
                            Text("无法读取本地配置。为保护现有环境，已停止写入。", Modifier.padding(24.dp))
                        } else {
                            var english by remember { mutableStateOf(preferences.getBoolean("en", false)) }
                            CompositionLocalProvider(LocalWords provides Words(english)) {
                                MultiShell(initial, supported, store, {
                                    english = !english
                                    preferences.edit { putBoolean("en", english) }
                                }) {
                                    Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                                }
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
private fun MultiShell(initial: Library, supported: Boolean, store: ProfileStore, toggleLanguage: () -> Unit, message: (String) -> Unit) {
    var library by remember { mutableStateOf(initial) }
    var editor by remember { mutableStateOf<Profile?>(null) }
    var session by remember { mutableStateOf<Session?>(null) }
    fun update(new: Library) {
        store.write(new)
        library = new
    }

    val t = LocalWords.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var engines by remember { mutableStateOf<Channel?>(null) }
    val launchPack = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val changed = runCatching { Profile.fromJson(JSONObject(result.data?.getStringExtra("updated") ?: "")) }.getOrNull()
            if (changed != null) library.profiles.find { it.id == changed.id }?.let {
                update(library.save(it.copy(bookmarks = changed.bookmarks)))
            }
        }
    }
    val active = session
    if (active != null) {
        val profile = library.profiles.first { it.id == active.id }
        CompositionLocalProvider(LocalWords provides t.localized(profile.env.ui)) {
            Browser(profile, active.check, save = { update(library.save(it)) }, leave = { session = null })
        }
        return
    }
    Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
        val editing = editor
        if (engines != null) {
            Engines(engines!!) { engines = null }
        } else if (editing != null) {
            Editor(editing, library, close = { editor = null }) {
                update(library.save(it))
                editor = null
            }
        } else {
            Dashboard(library, supported, toggleLanguage, { engines = Channel.C158 },
                launch = { profile, inspect ->
                    val system = profile.env.channel == Channel.SYSTEM
                    if (!EnginePackage(profile.env.channel).installed(context)) {
                        engines = profile.env.channel
                    } else if (system && profile.javaScript && profile.env.requiresScript && !WebEngine.canScript()) {
                        message(t("当前内核不支持页面模拟，请更新 WebView。", "Update WebView for page simulations."))
                    } else {
                        update(library.copy(recent = profile.id))
                        if (system) session = Session(profile.id, inspect)
                        else {
                            val json = profile.toJson().toString()
                            runCatching {
                                require(json.length < 180000)
                                launchPack.launch(Intent().setClassName(profile.env.channel.packageName, "app.multishell.browser.EngineActivity")
                                    .putExtra("profile", json)
                                    .putExtra("english", t.english)
                                    .putExtra("inspect", inspect))
                            }.onFailure { message(t("无法打开此内核，请确认安装状态及书签数量。", "Check engine installation and bookmark count.")) }
                        }
                    }
                },
                edit = { editor = it },
                remove = { profile, reset ->
                    if (reset) {
                        val fresh = profile.copy(id = UUID.randomUUID().toString())
                        update(Library(library.profiles.map { if (it.id == profile.id) fresh else it },
                            if (library.recent == profile.id) fresh.id else library.recent))
                    } else update(library.remove(profile.id))
                    Channel.entries.filter { it != Channel.SYSTEM && EnginePackage(it).installed(context) }.forEach { channel ->
                        context.sendBroadcast(Intent().setClassName(channel.packageName, "app.multishell.browser.ClearReceiver")
                            .putExtra("storage", profile.storageName), "app.multishell.browser.OPEN_ENGINE")
                    }
                    if (supported && !WebEngine.remove(profile.storageName)) {
                        message(t("旧环境已停用，下次启动时重试清理。", "The old profile is disabled. Cleanup will retry at startup."))
                    }
                })
        }
    }
}
