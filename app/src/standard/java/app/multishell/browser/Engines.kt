package app.multishell.browser

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import java.io.File
import java.net.URL
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

class EnginePackage(val channel: Channel) {
    val abi = Build.SUPPORTED_ABIS.firstOrNull { it == "arm64-v8a" || it == "x86_64" }
    private val version = BuildConfig.VERSION_NAME
    val name = "MultiShell-$version-${channel.fileId}-$abi.apk"
    private val resource = "${channel.fileId}-$abi.zip"
    val url = "https://github.com/Forever10kk/MultiShell/releases/download/engines-$version/$resource"

    fun file(context: Context) = File(context.cacheDir, "engines/$name")

    fun installed(context: Context): Boolean = runCatching {
        if (channel == Channel.SYSTEM) return WebEngine.supported()
        val pm = context.packageManager
        val installed = pm.getPackageInfo(channel.packageName, PackageManager.PackageInfoFlags.of(0L))
        installed.longVersionCode == BuildConfig.VERSION_CODE.toLong() && installed.versionName == version &&
            pm.checkSignatures(context.packageName, channel.packageName) == PackageManager.SIGNATURE_MATCH
    }.getOrDefault(false)

    // Do not trust a file name, download URL, or a checksum supplied by the same server.
    fun verify(context: Context, file: File): Boolean = runCatching {
        if (!file.isFile || abi == null) return false
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val pm = context.packageManager
        val apk = pm.getPackageArchiveInfo(file.path, flags) ?: return false
        val app = pm.getPackageInfo(context.packageName, flags)
        val signer = app.signingInfo?.apkContentsSigners?.singleOrNull() ?: return false
        apk.packageName == channel.packageName && apk.longVersionCode == app.longVersionCode &&
            apk.versionName == version && apk.signingInfo?.apkContentsSigners?.singleOrNull() == signer &&
            ZipFile(file).use { it.getEntry("lib/$abi/${channel.nativeLibrary}") != null }
    }.getOrDefault(false)

    suspend fun download(context: Context, report: (Int) -> Unit) = withContext(Dispatchers.IO) {
        check(abi != null)
        val dest = file(context)
        dest.parentFile!!.mkdirs()
        val part = File(dest.parentFile, name + ".part.apk")
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 20_000
            connection.readTimeout = 35_000
            connection.setRequestProperty("Accept-Encoding", "identity")
            check(connection.responseCode == 200 && connection.url.protocol == "https")
            val size = connection.contentLengthLong
            check(size in 1..260_000_000L)
            ZipInputStream(connection.inputStream.buffered()).use { input ->
                val entry = requireNotNull(input.nextEntry)
                check(entry.name == "engine.apk" && entry.size in 1..size)
                part.outputStream().buffered().use { out ->
                    val bytes = ByteArray(128 * 1024)
                    var count = 0L
                    var last = -1
                    while (true) {
                        ensureActive()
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
            check(verify(context, part))
            check(part.renameTo(dest))
        } finally {
            connection.disconnect()
            part.delete()
        }
    }

    fun install(context: Context) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".engines", file(context))
        context.startActivity(Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}

@Composable
fun Engines(initial: Channel = Channel.C158, close: () -> Unit) {
    val ctx = LocalContext.current
    val t = LocalWords.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(if (initial == Channel.SYSTEM) Channel.C158 else initial) }
    val pack = remember(selected) { EnginePackage(selected) }
    var ready by remember(selected) { mutableStateOf(false) }
    var installed by remember(selected) { mutableStateOf(false) }
    var checking by remember(selected) { mutableStateOf(true) }
    var error by remember(selected) { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var job by remember { mutableStateOf<Job?>(null) }
    var installAllowed by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf(false) }
    LifecycleResumeEffect(selected) {
        installAllowed = ctx.packageManager.canRequestPackageInstalls()
        installed = pack.installed(ctx)
        onPauseOrDispose { }
    }
    LaunchedEffect(selected, installed) {
        ready = withContext(Dispatchers.IO) {
            val file = pack.file(ctx)
            if (installed) { file.delete(); false } else pack.verify(ctx, file)
        }
        checking = false
    }
    val leave = { if (progress >= 0) cancel = true else close() }
    BackHandler { leave() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Action(t("返回", "Back"), Glyph.LEFT, onClick = leave)
            Spacer(Modifier.width(4.dp))
            Headline(t("内核管理", "Browser engines"))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EngineCard(t("下载内核", "Download engine"), Glyph.PLANET, pack.abi.orEmpty()) {
                if (progress < 0) {
                    Choice(t("内核类型", "Engine"), selected.family, listOf(Family.CHROMIUM, Family.FIREFOX),
                        { it.title }) { family -> if (family != selected.family) selected = Channel.entries.first { it.family == family } }
                    HorizontalDivider()
                    VersionPicker(selected) { selected = it }
                } else Note(selected.title)
                if (selected.previous) Note(t("历史版本仅供兼容性测试，请勿用于敏感账号。", "Older build for testing. Avoid sensitive accounts."), true)
                Note(if (selected.family == Family.CHROMIUM)
                    t("开源 Chromium · Cefrium 独立内核，非 Google Chrome 应用。", "Open-source Chromium via Cefrium, independent of Google Chrome.")
                    else t("Mozilla GeckoView · Firefox 使用的网页内核。", "Mozilla GeckoView · the web engine in Firefox."))
                when {
                    installed -> {
                        Note(t("已安装 · 可在环境设置中选择此版本", "Installed · Select this version in a profile"))
                        Primary(t("返回配置", "Done"), Glyph.CHECK, close)
                    }
                    pack.abi == null -> Note(t("目前支持 arm64-v8a 和 x86_64。", "Supports arm64-v8a and x86_64."), true)
                    checking -> Note(t("检查本地下载…", "Checking download…"))
                    progress >= 0 -> {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Note(if (progress == 100) t("正在核验签名…", "Verifying signature…") else "$progress%")
                        TextButton({ job?.cancel() }) { Text(t("取消下载", "Cancel download")) }
                    }
                    ready -> {
                        Note(t("下载完成 · 签名已核验", "Downloaded · Verified"))
                        if (!installAllowed) Note(t("请允许 MultiShell 安装应用，返回后点确认安装。",
                            "Allow MultiShell to install apps, then return to confirm."))
                        Primary(if (installAllowed) t("确认安装", "Install") else t("允许安装", "Allow installation"), Glyph.CHECK) {
                            runCatching {
                                if (installAllowed) pack.install(ctx)
                                else ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + ctx.packageName)))
                            }.onFailure { error = true }
                        }
                    }
                    else -> Primary(t("下载 ", "Download ") + selected.version, Glyph.NEXT) {
                        job = scope.launch {
                            error = false
                            progress = 0
                            try {
                                pack.download(ctx) { progress = it }
                                ready = true
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                error = true
                            } finally { progress = -1 }
                        }
                    }
                }
                if (error) Note(t("未能完成，请检查 GitHub 连接、剩余空间和安装权限后重试。", "Check GitHub connectivity, storage and installation permissions."), true)
            }
            Note(t("从本项目 GitHub 下载签名内核包（约 95–155 MB）。由 Android 确认安装。不同版本可以同时保留，登录数据各自独立。", "Download signed packs from GitHub (95–155 MB). Confirm installation in Android. Versions coexist with separate site data."))
            val provider = WebEngine.provider()
            EngineCard("Chromium · WebView", Glyph.GLOBE, provider?.versionName ?: "—") {
                Note(if (WebEngine.supported()) t("系统提供 · 已就绪", "Provided by Android · Ready")
                    else t("系统内核暂不支持多环境隔离", "System provider does not support isolated profiles"))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (cancel) AlertDialog(onDismissRequest = { cancel = false },
        title = { Text(t("离开会取消下载", "Leaving cancels the download")) },
        confirmButton = { TextButton({ job?.cancel(); close() }) { Text(t("离开", "Leave")) } },
        dismissButton = { TextButton({ cancel = false }) { Text(t("继续下载", "Keep downloading")) } })
}

@Composable
fun VersionPicker(current: Channel, select: (Channel) -> Unit) {
    val t = LocalWords.current
    val context = LocalContext.current
    var installed by remember { mutableStateOf(setOf<Channel>()) }
    LifecycleResumeEffect(current.family) {
        installed = Channel.entries.filter { it.family == current.family && EnginePackage(it).installed(context) }.toSet()
        onPauseOrDispose {}
    }
    Choice(t("内核版本", "Version"), current, Channel.entries.filter { it.family == current.family },
        { it.version + if (it in installed) t(" · 已安装", " · Installed") else "" }, onPick = select)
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
