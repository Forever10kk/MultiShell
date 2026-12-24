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
import javax.net.ssl.HttpsURLConnection

object EnginePackage {
    val abi = Build.SUPPORTED_ABIS.firstOrNull { it == "arm64-v8a" || it == "x86_64" }
    private val version = BuildConfig.VERSION_NAME
    val name = "MultiShell-$version-Gecko-$abi.apk"
    val url = "https://github.com/Forever10kk/MultiShell/releases/download/v$version/$name"

    fun file(context: Context) = File(context.cacheDir, "engines/$name")

    // Do not trust a file name, download URL, or a checksum supplied by the same server.
    fun verify(context: Context, file: File): Boolean = runCatching {
        if (!file.isFile || abi == null) return false
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val pm = context.packageManager
        val apk = pm.getPackageArchiveInfo(file.path, flags) ?: return false
        val app = pm.getPackageInfo(context.packageName, flags)
        val signer = app.signingInfo?.apkContentsSigners?.singleOrNull() ?: return false
        apk.packageName == context.packageName && apk.longVersionCode == app.longVersionCode &&
            apk.versionName == version && apk.signingInfo?.apkContentsSigners?.singleOrNull() == signer &&
            ZipFile(file).use { it.getEntry("lib/$abi/libxul.so") != null }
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
            check(size in 1..210_000_000L)
            connection.inputStream.use { input ->
                part.outputStream().buffered().use { out ->
                    val bytes = ByteArray(128 * 1024)
                    var count = 0L
                    var last = -1
                    while (true) {
                        ensureActive()
                        val n = input.read(bytes)
                        if (n == -1) break
                        count += n
                        check(count <= size)
                        out.write(bytes, 0, n)
                        val percent = (100 * count / size).toInt()
                        if (last != percent) {
                            last = percent
                            withContext(Dispatchers.Main) { report(percent) }
                        }
                    }
                    check(count == size)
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
fun Engines(close: () -> Unit) {
    val ctx = LocalContext.current
    val t = LocalWords.current
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var job by remember { mutableStateOf<Job?>(null) }
    var installAllowed by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        installAllowed = ctx.packageManager.canRequestPackageInstalls()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        val file = EnginePackage.file(ctx)
        withContext(Dispatchers.IO) {
            if (OptionalEngine.available) file.delete()
            else ready = EnginePackage.verify(ctx, file)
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
            val provider = WebEngine.provider()
            EngineCard("Chromium · WebView", Glyph.GLOBE, provider?.versionName ?: "—") {
                Note(if (WebEngine.supported()) t("系统提供 · 已就绪", "Provided by Android · Ready")
                    else t("系统内核暂不支持多环境隔离", "System provider does not support isolated profiles"))
                Note(provider?.packageName.orEmpty())
            }
            EngineCard("Firefox · Gecko", Glyph.PLANET, "162.0 · " + EnginePackage.abi.orEmpty()) {
                if (OptionalEngine.available) {
                    Note(t("已安装。可在编辑环境时选择此内核。", "Installed. Select it when editing a profile."))
                } else if (EnginePackage.abi == null) {
                    Note(t("当前扩展包支持 arm64-v8a 和 x86_64。", "Available for arm64-v8a and x86_64."), true)
                } else {
                    Note(t("从本项目 GitHub 下载约 100 MB 的 Gecko 扩展版，核验签名后由 Android 确认覆盖安装。环境配置会保留，两个内核的登录数据各自独立。",
                        "Download the Gecko edition (about 100 MB) from this project’s GitHub. Android will ask to install the verified update. Profiles are preserved. Each engine keeps separate logins."))
                    when {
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
                                    if (installAllowed) EnginePackage.install(ctx)
                                    else ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + ctx.packageName)))
                                }.onFailure { error = true }
                            }
                        }
                        else -> Primary(t("下载 Gecko 内核", "Download Gecko"), Glyph.NEXT) {
                            job = scope.launch {
                                error = false
                                progress = 0
                                try {
                                    EnginePackage.download(ctx) { progress = it }
                                    ready = true
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    error = true
                                } finally { progress = -1 }
                            }
                        }
                    }
                    if (error) Note(t("下载、签名校验或安装未完成，请检查网络、存储空间及安装权限后重试。",
                        "Check your network, storage space and installation permissions, then retry."), true)
                }
            }
            Note(t("在「编辑环境 → 基本设置 → 浏览器内核」中选择。切换只影响所选环境，不改变系统的 WebView 设置。",
                "Choose an engine under Edit profile → General. The device-wide WebView setting stays unchanged."))
            Spacer(Modifier.height(16.dp))
        }
    }
    if (cancel) AlertDialog(onDismissRequest = { cancel = false },
        title = { Text(t("离开会取消下载", "Leaving cancels the download")) },
        confirmButton = { TextButton({ job?.cancel(); close() }) { Text(t("离开", "Leave")) } },
        dismissButton = { TextButton({ cancel = false }) { Text(t("继续下载", "Keep downloading")) } })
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
