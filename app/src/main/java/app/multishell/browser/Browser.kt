package app.multishell.browser

import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.*
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun Browser(profile: Profile, inspect: Boolean, save: (Profile) -> Unit, leave: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val addressFocus = remember { FocusRequester() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var target by remember { mutableStateOf(if (inspect) Address.CHECK else profile.home) }
    var actual by remember { mutableStateOf(target) }
    var view by remember { mutableStateOf<WebView?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var back by remember { mutableStateOf(false) }
    var forward by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(TextFieldValue()) }
    val start = target.isEmpty()
    val favorite = actual in profile.bookmarks
    fun notice(value: String) = Toast.makeText(context, value, Toast.LENGTH_SHORT).show()
    fun open(url: String) {
        focus.clearFocus()
        if (!Address.isSite(url)) {
            notice("仅支持有效的 HTTPS 网址")
            return
        }
        error = null
        actual = url
        target = url
        view?.loadUrl(url)
    }
    fun home() {
        focus.clearFocus()
        target = ""
        actual = ""
        error = null
        failed = false
        progress = 0
        back = false
        forward = false
    }
    fun navigateBack() {
        when {
            editing -> focus.clearFocus()
            back && !failed -> view?.goBack()
            !start -> home()
            else -> leave()
        }
    }
    BackHandler { navigateBack() }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> view?.let {
                    it.onPause()
                    WebEngine.flush(it)
                }
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Column(Modifier.fillMaxSize().background(White)) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Action("返回环境列表", Glyph.GRID, badges[profile.color].color) { leave() }
            Row(Modifier.weight(1f).background(Paper, RoundedCornerShape(16.dp))
                .heightIn(min = 46.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val trusted = !start && !editing && error == null && progress == 100 && actual.startsWith("https://")
                Mark(if (trusted) Glyph.LOCK else Glyph.SEARCH, Quiet, 17)
                Spacer(Modifier.width(8.dp))
                if (!editing) {
                    Text(if (start) "搜索或输入网址" else actual, color = if (start) Quiet else Ink,
                        fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).semantics { contentDescription = "地址栏" }
                            .clickable {
                                draft = TextFieldValue(actual, TextRange(0, actual.length))
                                editing = true
                            }.padding(vertical = 12.dp))
                } else {
                    var hadFocus by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { addressFocus.requestFocus() }
                    BasicTextField(draft, { draft = it },
                        modifier = Modifier.weight(1f).semantics { contentDescription = "编辑网址" }
                            .focusRequester(addressFocus).onFocusChanged {
                                if (it.isFocused) hadFocus = true else if (hadFocus) editing = false
                            }.padding(vertical = 12.dp),
                        textStyle = TextStyle(color = Ink, fontSize = 15.sp), singleLine = true,
                        cursorBrush = SolidColor(Accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri,
                            autoCorrectEnabled = false, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            val url = Address.resolve(draft.text)
                            if (url == null) notice("请输入关键词或 HTTPS 网址") else open(url)
                        }),
                        decorationBox = { input ->
                            Box {
                                if (draft.text.isBlank()) Text("搜索或输入网址", color = Quiet,
                                    maxLines = 1, fontSize = 15.sp)
                                input()
                            }
                        })
                }
                if (editing) Action("清空地址", Glyph.CROSS, Quiet) { draft = TextFieldValue() }
                else if (!start) Action(if (favorite) "移除书签" else "添加书签", Glyph.STAR,
                    if (favorite) Accent else Quiet, fill = favorite) {
                    save(profile.toggleBookmark(actual))
                }
            }
            Box {
                Action("浏览菜单", Glyph.MORE) { menu = true }
                DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
                    Text(profile.name, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        fontWeight = FontWeight.Bold, maxLines = 1)
                    MenuAction("环境自检", Glyph.SHIELD) { menu = false; open(Address.CHECK) }
                    MenuAction("查看书签", Glyph.STAR) { menu = false; home() }
                    MenuAction("切换环境", Glyph.STACK) { menu = false; leave() }
                }
            }
        }
        if (!start && progress in 1..99 && error == null) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp))
        } else HorizontalDivider(Modifier.height(2.dp), color = Paper)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (start) {
                StartPage(profile, ::open) { save(profile.toggleBookmark(it)) }
            } else if (!failed) {
                val web = remember { runCatching { WebEngine.create(context, profile) }.getOrNull() }
                if (web == null) {
                    LaunchedEffect(Unit) { failed = true }
                } else {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            view = web
                            web.webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(v: WebView, p: Int) {
                                    if (view === v) progress = p
                                }
                            }
                            web.webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                                    val block = req.url.scheme != "https"
                                    if (block && req.isForMainFrame) notice("已阻止非 HTTPS 链接")
                                    return block
                                }
                                override fun shouldInterceptRequest(v: WebView, req: WebResourceRequest) =
                                    WebEngine.checkResponse(context, req)

                                override fun onPageStarted(v: WebView, url: String, icon: Bitmap?) {
                                    if (view !== v) return
                                    actual = url
                                    error = null
                                }
                                override fun doUpdateVisitedHistory(v: WebView, url: String, reload: Boolean) {
                                    if (view !== v) return
                                    actual = url
                                    back = v.canGoBack()
                                    forward = v.canGoForward()
                                }
                                override fun onPageFinished(v: WebView, url: String) {
                                    if (view !== v) return
                                    back = v.canGoBack()
                                    forward = v.canGoForward()
                                }
                                override fun onReceivedError(v: WebView, req: WebResourceRequest, e: WebResourceError) {
                                    if (req.isForMainFrame && view === v) error = "网页无法打开，请检查网址和网络连接。"
                                }
                                override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, e: SslError) {
                                    handler.cancel()
                                    if (view === v && e.url == actual) error = "网站证书无效，连接已停止。"
                                }
                                override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                                    if (view === v) {
                                        view = null
                                        failed = true
                                    }
                                    return true
                                }
                            }
                            web.loadUrl(target)
                            web
                        },
                        onRelease = { v ->
                            if (view === v) {
                                view = null
                                v.stopLoading()
                                WebEngine.flush(v)
                            }
                            v.destroy()
                        }
                    )
                }
            }
            if (failed || error != null) {
                Column(Modifier.fillMaxSize().background(Paper).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Mark(Glyph.INFO, Quiet, 34)
                    Spacer(Modifier.height(14.dp))
                    Text(if (failed) "无法启动隔离页面，请重新打开环境。" else error.orEmpty(), color = Quiet)
                    TextButton({ if (failed) leave() else open(actual) }) {
                        Text(if (failed) "返回环境列表" else "重试")
                    }
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Action("后退", Glyph.BACK, enabled = !start, onClick = ::navigateBack)
            Action("前进", Glyph.FORWARD, enabled = forward && !failed) { view?.goForward() }
            Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { leave() }
                .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center) {
                val badge = badges[profile.color]
                Mark(badge.icon, badge.color, 17)
                Spacer(Modifier.width(6.dp))
                Text(profile.name, fontSize = 13.sp, color = badge.color, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Action("刷新", Glyph.REFRESH, enabled = !start && !failed) { view?.reload() }
            Action("主页", Glyph.HOME) { if (profile.home.isBlank()) home() else open(profile.home) }
        }
    }
}

@Composable
private fun StartPage(profile: Profile, open: (String) -> Unit, removeBookmark: (String) -> Unit) {
    Column(Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        ProfileIcon(profile.color, 72)
        Spacer(Modifier.height(18.dp))
        Headline(profile.name)
        Spacer(Modifier.height(6.dp))
        Text(profile.mode.label + "  ·  独立存储", color = Quiet, fontSize = 14.sp)
        Spacer(Modifier.height(32.dp))
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(White)
            .clickable { open(Address.CHECK) }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.SHIELD, Accent, 24)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("环境自检", fontWeight = FontWeight.Bold)
                Text("查看隔离标记和浏览器特征", fontSize = 13.sp, color = Quiet)
            }
            Mark(Glyph.FORWARD, Quiet, 18)
        }
        Spacer(Modifier.height(28.dp))
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("我的书签", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (profile.bookmarks.isEmpty()) {
                Text("访问网页时，点击地址栏的星标即可收藏。", color = Quiet, fontSize = 14.sp)
            }
            profile.bookmarks.forEach { url ->
                Row(Modifier.clip(RoundedCornerShape(16.dp)).background(White)
                    .clickable { open(url) }.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (url == Address.CHECK) "环境自检" else url.removePrefix("https://"),
                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Action("移除书签", Glyph.STAR, Accent, fill = true) { removeBookmark(url) }
                }
            }
        }
    }
}
