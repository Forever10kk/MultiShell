package app.multishell.browser

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import org.json.JSONObject

private const val HOST = "app.multishell.browser"

class EngineActivity : ComponentActivity() {
    var shutdown: (suspend () -> Unit)? = null

    // The signed 152/154 adapters store their owner under a fixed preference
    // name. Scope that file to the same verified pair as the SDK's data directory.
    override fun getSharedPreferences(name: String?, mode: Int): android.content.SharedPreferences {
        if (name == "legacy-store" && BuildConfig.ENGINE == "base") {
            val key = requireNotNull(intent.getStringExtra("engineKey"))
            val storage = requireNotNull(intent.getStringExtra("storage"))
            return super.getSharedPreferences("legacy-store_${key}_$storage", mode)
        }
        return super.getSharedPreferences(name, mode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (callingPackage != HOST || packageManager.checkSignatures(packageName, HOST) != PackageManager.SIGNATURE_MATCH) {
            finish()
            return
        }
        val initial = runCatching {
            Profile.fromJson(JSONObject(requireNotNull(intent.getStringExtra("profile"))))
        }.getOrNull()
        val hosted = BuildConfig.ENGINE == "base"
        val channel = if (hosted) intent.getStringExtra("engineKey") else BuildConfig.ENGINE
        if (initial == null || initial.env.channel.key != channel ||
            hosted && initial.storageName != intent.getStringExtra("storage") ||
            initial.env.validate() != null || (initial.home.isNotEmpty() && !Address.isSite(initial.home))) {
            finish()
            return
        }
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.light(0, 0),
            navigationBarStyle = androidx.activity.SystemBarStyle.light(0, 0)
        )
        val words = Words(intent.getBooleanExtra("english", false)).localized(initial.env)
        setContent {
            var profile by remember { mutableStateOf(initial) }
            var closing by remember { mutableStateOf(false) }
            MaterialTheme(colorScheme = ShellColors) {
                Surface(Modifier.fillMaxSize(), color = Paper) {
                    CompositionLocalProvider(LocalWords provides words) {
                        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                            if (closing) {
                                androidx.activity.compose.BackHandler {}
                                CircularProgressIndicator(Modifier.align(androidx.compose.ui.Alignment.Center))
                                // Removing Browser first releases its native view and requests a cookie flush.
                                LaunchedEffect(Unit) {
                                    try {
                                        shutdown?.invoke()
                                    } finally { finish() }
                                }
                            } else Browser(profile, intent.getBooleanExtra("inspect", false), save = {
                                val json = it.toJson().toString()
                                if (json.length < 180000) {
                                    profile = it
                                    setResult(RESULT_OK, Intent().putExtra("updated", json))
                                } else android.widget.Toast.makeText(this@EngineActivity,
                                    words("书签已满", "Bookmarks full"), android.widget.Toast.LENGTH_SHORT).show()
                            }, leave = { if (shutdown == null) finish() else closing = true })
                        }
                    }
                }
            }
        }
    }
}

// The sender must hold the host's signature permission. Clearing also rotates the UUID in the host.
class ClearReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("storage") ?: return
        if (name.matches(Regex("shell_[0-9a-f-]{36}"))) runCatching { OptionalEngine.clear(context, name) }
    }
}
