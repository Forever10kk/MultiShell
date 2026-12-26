package app.multishell.browser

import androidx.core.content.edit
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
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
import androidx.compose.runtime.saveable.rememberSaveable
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

// Only the durable profile owns bookmarks. Give every visit a fresh storage ID,
// including the first visit after the system killed a previous process.
internal data class Session(val id: String, val check: Boolean, val visit: String = UUID.randomUUID().toString()) {
    fun open(profile: Profile): Profile {
        require(profile.id == id)
        return profile.copy(id = visit)
    }

    fun merge(library: Library, result: Profile): Library {
        if (result.id != visit) return library
        val saved = library.profiles.firstOrNull { it.id == id } ?: return library
        return library.save(saved.copy(bookmarks = result.bookmarks))
    }
}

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
    var pending by remember { mutableStateOf<Session?>(null) }
    val cleanup = rememberCoroutineScope()
    var packOwner by rememberSaveable { mutableStateOf<String?>(null) }
    var packVisit by rememberSaveable { mutableStateOf<String?>(null) }
    // Snapshot abandoned directories before the first launch can create a new one.
    LaunchedEffect(Unit) {
        val stale = EngineStorage.abandoned(context, packVisit)
        withContext(Dispatchers.IO) {
            stale.forEach { runCatching { EngineStorage.clear(context, it) } }
            EngineStorage.cleanUp(context)
            WebEngine.removePreviousRoots(context)
        }
    }
    var preparing by remember { mutableStateOf(false) }
    fun discardPack() {
        val visit = packVisit ?: return
        packVisit = null
        packOwner = null
        cleanup.launch(Dispatchers.IO) {
            runCatching { EngineStorage.clear(context, "shell_$visit") }
            EngineStorage.cleanUp(context)
        }
    }
    val launchPack = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_FIRST_USER) {
            message(t("内核已切换，请重新打开环境。", "Engine changed. Reopen the profile."))
        }
        if (result.resultCode == Activity.RESULT_OK) {
            val changed = runCatching { Profile.fromJson(JSONObject(result.data?.getStringExtra("updated") ?: "")) }.getOrNull()
            val owner = packOwner
            val visit = packVisit
            if (changed != null && owner != null && visit != null) {
                update(Session(owner, false, visit).merge(library, changed))
            }
        }
        discardPack()
    }
    fun openProfile(profile: Profile, inspect: Boolean) {
        if (preparing || packVisit != null) return
        val channel = profile.env.channel
        if (inspect && !profile.javaScript) {
            message(t("请在「隐私图形」开启 JavaScript 后自检。", "Enable JavaScript in Privacy to run checks."))
            return
        }
        if (!EnginePackage(channel).installed(context)) {
            pending = Session(profile.id, inspect)
            engines = channel
            return
        }
        if (channel == Channel.SYSTEM && profile.javaScript && profile.env.requiresScript && !WebEngine.canScript()) {
            message(t("当前内核不支持页面模拟，请更新 WebView。", "Update WebView for page simulations."))
            return
        }
        update(library.copy(recent = profile.id))
        val next = Session(profile.id, inspect)
        if (channel == Channel.SYSTEM) {
            session = next
            return
        }
        preparing = true
        packOwner = next.id
        packVisit = next.visit
        cleanup.launch {
            try {
                val intent = withContext(Dispatchers.IO) {
                    val temporary = next.open(profile)
                    val json = temporary.toJson().toString()
                    require(json.length < 180000)
                    EngineStorage(context, channel).intent(context, temporary)
                        .putExtra("profile", json)
                        .putExtra("english", t.localized(profile.env).english)
                        .putExtra("inspect", inspect)
                }
                launchPack.launch(intent)
            } catch (e: CancellationException) {
                discardPack()
                throw e
            } catch (e: Exception) {
                discardPack()
                message(t("无法打开内核，请检查可用空间、内核状态和书签数量。", "Check available space, engine status and bookmark count."))
            } finally { preparing = false }
        }
    }

    val active = session
    if (active != null) {
        val profile = active.open(library.profiles.first { it.id == active.id })
        key(active.visit) {
            DisposableEffect(active.visit) {
                onDispose { WebEngine.discard(profile.storageName) }
            }
            CompositionLocalProvider(LocalWords provides t.localized(profile.env)) {
                Browser(profile, active.check, save = { update(active.merge(library, it)) }, leave = { session = null })
            }
        }
        return
    }
    Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
        val editing = editor
        if (preparing) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else if (engines != null) {
            val request = pending
            val waiting = library.profiles.find { it.id == request?.id }
            if (request != null && waiting != null) {
                Engines(engines!!, onUse = { selected ->
                    val configured = waiting.copy(env = waiting.env.copy(channel = selected))
                    if (configured != waiting) update(library.save(configured))
                    openProfile(configured, request.check)
                }, resumeCheck = request.check) { pending = null; engines = null }
            } else Engines(engines!!) { engines = null }
        } else if (editing != null) {
            Editor(editing, library, close = { editor = null }) { profile, inspect ->
                update(library.save(profile))
                editor = null
                if (inspect) openProfile(profile, true)
            }
        } else {
            Dashboard(library, supported, toggleLanguage, { engines = Channel.C158 },
                launch = ::openProfile,
                edit = { editor = it },
                remove = { profile, reset ->
                    if (reset) {
                        val fresh = profile.copy(id = UUID.randomUUID().toString())
                        update(Library(library.profiles.map { if (it.id == profile.id) fresh else it },
                            if (library.recent == profile.id) fresh.id else library.recent))
                    } else update(library.remove(profile.id))
                    runCatching { EngineStorage.clear(context, profile.storageName) }
                        .onFailure { message(t("部分旧数据未能清理。", "Some previous data could not be removed.")) }
                    cleanup.launch(Dispatchers.IO) { EngineStorage.cleanUp(context) }
                    if (supported && !WebEngine.remove(profile.storageName)) {
                        message(t("旧环境已停用，下次启动时重试清理。", "The old profile is disabled. Cleanup will retry at startup."))
                    }
                })
        }
    }
}
