package app.multishell.browser

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import java.io.File
import java.io.InputStream
import java.net.URL
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

class EnginePackage(val channel: Channel) {
    val abi = Build.SUPPORTED_ABIS.firstOrNull { it == "arm64-v8a" || it == "x86_64" }
    private val version = channel.revisionName
    val resource = "${channel.fileId}-$abi.zip"
    val url = "https://github.com/Forever10kk/MultiShell/releases/download/engines-$version/$resource"

    fun installed(context: Context): Boolean =
        if (channel == Channel.SYSTEM) WebEngine.supported() else EngineStorage(context, channel).ready()

    // Do not trust a file name, download URL, or a checksum supplied by the same server.
    fun verify(context: Context, file: File): Boolean = runCatching {
        if (!file.isFile || abi == null) return false
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val pm = context.packageManager
        val apk = pm.getPackageArchiveInfo(file.path, flags) ?: return false
        val app = pm.getPackageInfo(context.packageName, flags)
        val signer = app.signingInfo?.apkContentsSigners?.singleOrNull() ?: return false
        apk.packageName == channel.packageName && apk.longVersionCode == channel.revision.toLong() &&
            apk.versionName == version && apk.signingInfo?.apkContentsSigners?.singleOrNull() == signer &&
            ZipFile(file).use { it.getEntry("lib/$abi/${channel.nativeLibrary}") != null }
    }.getOrDefault(false)

    suspend fun prepare(context: Context, source: Uri?, report: (Int) -> Unit) = withContext(Dispatchers.IO) {
        check(abi != null && channel != Channel.SYSTEM)
        val part = File.createTempFile("engine-", ".part.apk", context.cacheDir)
        try {
            if (source == null) {
                val connection = URL(url).openConnection() as HttpsURLConnection
                try {
                    connection.connectTimeout = 20_000
                    connection.readTimeout = 35_000
                    connection.setRequestProperty("Accept-Encoding", "identity")
                    check(connection.responseCode == 200 && connection.url.protocol == "https")
                    check(connection.contentLengthLong in 1..MAX_BYTES)
                    unpack(connection.inputStream, part, report)
                } finally { connection.disconnect() }
            } else {
                require(source.scheme == "content")
                unpack(requireNotNull(context.contentResolver.openInputStream(source)), part, report)
            }
            ensureActive()
            check(verify(context, part))
            EngineStorage(context, channel).stage(this@EnginePackage, part)
        } finally { part.delete() }
    }

    // The local picker and the network path both verify the same signed component.
    private suspend fun unpack(raw: InputStream, part: File, report: (Int) -> Unit) {
        ZipInputStream(raw.buffered()).use { input ->
            val entry = requireNotNull(input.nextEntry)
            check(entry.name == "engine.apk" && entry.method == java.util.zip.ZipEntry.STORED &&
                entry.size in 1..MAX_BYTES && entry.compressedSize == entry.size)
            part.outputStream().buffered().use { out ->
                check(part.setReadOnly())
                val bytes = ByteArray(128 * 1024)
                var count = 0L
                var last = -1
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(bytes)
                    if (n == -1) break
                    count += n
                    check(count <= entry.size)
                    out.write(bytes, 0, n)
                    val percent = (100 * count / entry.size).toInt()
                    if (last != percent) {
                        last = percent
                        withContext(Dispatchers.Main) { report(percent) }
                    }
                }
                check(count == entry.size)
            }
        }
    }

    companion object { private const val MAX_BYTES = 260_000_000L }

}

@Composable
fun Engines(initial: Channel = Channel.C158, onUse: ((Channel) -> Unit)? = null,
            resumeCheck: Boolean? = null, close: () -> Unit) {
    val ctx = LocalContext.current
    val t = LocalWords.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(if (initial == Channel.SYSTEM) Channel.C158 else initial) }
    val pack = remember(selected) { EnginePackage(selected) }
    var remove by remember(selected) { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var installed by remember(selected) { mutableStateOf(false) }
    var checking by remember(selected) { mutableStateOf(true) }
    var error by remember(selected) { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var job by remember { mutableStateOf<Job?>(null) }
    var cancel by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        installed = pack.installed(ctx)
        checking = false
    }
    fun prepare(source: Uri?) {
        if (job?.isActive == true || removing) return
        job = scope.launch {
            error = false
            progress = 0
            try {
                pack.prepare(ctx, source) { progress = it }
                installed = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally { progress = -1 }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) prepare(uri)
    }
    val leave: () -> Unit = {
        if (progress >= 0) cancel = true else if (!removing) close()
    }
    BackHandler { leave() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Action(t("返回", "Back"), Glyph.LEFT, onClick = leave)
            Spacer(Modifier.width(4.dp))
            Headline(t("内核管理", "Browser engines"))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EngineCard(t("选择内核", "Choose engine"), Glyph.PLANET, pack.abi.orEmpty()) {
                if (progress < 0 && !removing) {
                    Choice(t("内核类型", "Engine"), selected.family, listOf(Family.CHROMIUM, Family.FIREFOX),
                        { it.title }) { family -> if (family != selected.family) selected = Channel.entries.first { it.family == family } }
                    HorizontalDivider()
                    VersionPicker(selected, installed) { selected = it }
                } else Note(selected.title)
                if (selected.singleProfile) Note(t("此历史版本只支持一个环境。切换到另一环境前需清除原环境数据。页面配置在加载完成后应用。", "One profile per legacy version. Clear its site data before reuse. Page options apply after loading."), true)
                if (selected.previous) Note(t("历史版本仅供兼容性测试，请勿用于敏感账号。", "Older build for testing. Avoid sensitive accounts."), true)
                Note(if (selected.family == Family.CHROMIUM)
                    t("开源 Chromium · Cefrium 独立内核，非 Google Chrome 应用。", "Open-source Chromium via Cefrium, independent of Google Chrome.")
                    else t("Mozilla GeckoView · Firefox 使用的网页内核。", "Mozilla GeckoView · the web engine in Firefox."))
                when {
                    removing -> Note(t("正在移除内核…", "Removing engine…"))
                    installed -> {
                        Note(t("已就绪 · 可在环境设置中选择此版本", "Ready · Select this version in a profile"))
                        val action = when {
                            resumeCheck == true && selected != initial -> t("切换并自检", "Switch and check")
                            resumeCheck == true -> t("继续自检", "Run check")
                            resumeCheck == false && selected != initial -> t("切换并打开", "Switch and open")
                            resumeCheck == false -> t("打开环境", "Open profile")
                            onUse != null -> t("使用此版本", "Use this version")
                            else -> t("完成", "Done")
                        }
                        Primary(action, Glyph.CHECK) {
                            onUse?.invoke(selected)
                            close()
                        }
                        TextButton({ remove = true }) { Text(t("移除内核", "Remove engine")) }
                    }
                    pack.abi == null -> Note(t("目前支持 arm64-v8a 和 x86_64。", "Supports arm64-v8a and x86_64."), true)
                    checking -> Note(t("检查本地下载…", "Checking download…"))
                    progress >= 0 -> {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Note(if (progress == 100) t("正在校验并解压内核…", "Verifying and extracting…") else "$progress%")
                        TextButton({ job?.cancel() }) { Text(t("取消操作", "Cancel download")) }
                    }
                    else -> {
                        Primary(t("下载 ", "Download ") + selected.version, Glyph.NEXT) { prepare(null) }
                        OutlinedButton({ picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                            Modifier.fillMaxWidth()) { Text(t("从本地导入 ZIP", "Import ZIP from device")) }
                        Note(t("本地文件无需解压", "Import without extracting") + " · " + pack.resource)
                    }
                }
                if (error) Note(t("操作未完成。请检查所选版本、架构、文件签名、网络和存储空间。", "Check the version, architecture, signature, connection and available space."), true)
            }
            Note(t("可从 GitHub 下载或导入本地签名组件。校验后即可使用，无需安装其他应用。", "Download components from GitHub or import signed ZIP files. Use it immediately after verification without installing another app."))
            val provider = WebEngine.provider()
            EngineCard("Chromium · WebView", Glyph.GLOBE, provider?.versionName ?: "—") {
                Note(if (WebEngine.supported()) t("系统提供 · 已就绪", "Provided by Android · Ready")
                    else t("系统内核暂不支持多环境隔离", "System provider does not support isolated profiles"))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (remove) AlertDialog(onDismissRequest = { remove = false },
        title = { Text(t("移除内核", "Remove engine") + " " + selected.version) },
        text = { Text(t("保留网站数据和环境配置。重新下载后可继续使用。", "Website data and profiles will be kept for later use.")) },
        confirmButton = { TextButton({
            remove = false
            removing = true
            val storage = EngineStorage(ctx, selected)
            job = scope.launch {
                try {
                    error = !withContext(Dispatchers.IO) { runCatching { storage.remove() }.getOrDefault(false) }
                    installed = storage.ready()
                } finally { removing = false }
            }
        }) { Text(t("移除", "Remove")) } },
        dismissButton = { TextButton({ remove = false }) { Text(t("取消", "Cancel")) } })
    if (cancel) AlertDialog(onDismissRequest = { cancel = false },
        title = { Text(t("离开会取消操作", "Leaving cancels the download")) },
        confirmButton = { TextButton({ job?.cancel(); close() }) { Text(t("离开", "Leave")) } },
        dismissButton = { TextButton({ cancel = false }) { Text(t("继续操作", "Keep downloading")) } })
}

@Composable
fun VersionPicker(current: Channel, refresh: Boolean? = null, select: (Channel) -> Unit) {
    val t = LocalWords.current
    val context = LocalContext.current
    var installed by remember { mutableStateOf(setOf<Channel>()) }
    LifecycleResumeEffect(current.family, refresh) {
        installed = Channel.entries.filter { it.family == current.family && EnginePackage(it).installed(context) }.toSet()
        onPauseOrDispose {}
    }
    Choice(t("内核版本", "Version"), current, Channel.entries.filter { it.family == current.family },
        { it.version + if (it in installed) t(" · 已就绪", " · Ready") else t(" · 可下载", " · Online") }, onPick = select)
}

@Composable
private fun EngineCard(title: String, glyph: Glyph, version: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(White, RoundedCornerShape(22.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(glyph, Accent, 26)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Note(version)
            }
        }
        HorizontalDivider()
        content()
    }
}
