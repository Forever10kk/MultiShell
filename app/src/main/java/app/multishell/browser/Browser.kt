package app.multishell.browser

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import kotlin.math.min
import kotlin.math.roundToInt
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
    val t = LocalWords.current
    val context = LocalContext.current
    val tabs = remember { mutableStateListOf(BrowserTab(if (inspect) Address.CHECK else profile.home)) }
    var selected by remember { mutableStateOf(tabs.first()) }
    var overview by remember { mutableStateOf(false) }
    fun add(tab: BrowserTab) {
        tabs.add(tab)
        selected = tab
        overview = false
    }
    fun close(tab: BrowserTab) {
        val index = tabs.indexOf(tab)
        if (index < 0) return
        tabs.removeAt(index)
        tab.releasePending()
        if (tabs.isEmpty()) tabs.add(BrowserTab(""))
        if (selected === tab) selected = tabs[(index - 1).coerceIn(0, tabs.lastIndex)]
    }
    DisposableEffect(Unit) { onDispose { tabs.forEach { it.releasePending() } } }
    fun configure(tab: BrowserTab) {
        tab.events.newTab = { url -> if (Address.isSite(url)) add(BrowserTab(url)) }
        tab.events.adoptTab = { url, create ->
            val child = BrowserTab(url.ifEmpty { "about:blank" })
            configure(child)
            create(child.events).also { child.engine = it; add(child) }
        }
        tab.events.closeTab = { close(tab) }
    }
    Box(Modifier.fillMaxSize()) {
        tabs.forEach { tab -> key(tab) {
            configure(tab)
            val active = tab === selected
            Box(Modifier.fillMaxSize().then(if (active) Modifier else Modifier.clearAndSetSemantics {})
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { if (active) placeable.placeRelative(0, 0) }
                }) {
                BrowserPage(profile, tab, active, tabs.size, save, leave,
                    newTab = { add(BrowserTab("")) }, showTabs = { overview = true }, closeTab = { close(tab) },
                    popup = { message ->
                        val child = BrowserTab("about:blank")
                        child.web = WebEngine.create(context, profile)
                        child.transport = message
                        add(child)
                    })
            }
        } }
    }
    if (overview) AlertDialog(onDismissRequest = { overview = false },
        title = { Text(t("标签页", "Tabs") + " · " + tabs.size) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                tabs.forEachIndexed { index, tab ->
                    Row(Modifier.fillMaxWidth().background(if (tab === selected) Paper else White)
                        .clickable { selected = tab; overview = false }.padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                            Text("${index + 1}. " + tab.title.ifBlank { t("新标签页", "New tab") },
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (tab.actual.isNotBlank() && tab.actual != "about:blank")
                                Text(tab.actual, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Quiet, fontSize = 12.sp)
                        }
                        Action(t("关闭标签页", "Close tab") + " ${index + 1}", Glyph.CROSS) { close(tab) }
                    }
                }
            }
        }, confirmButton = { TextButton({ add(BrowserTab("")) }) { Text(t("新标签页", "New tab")) } },
        dismissButton = { TextButton({ overview = false }) { Text(t("完成", "Done")) } })
}

private class BrowserTab(val initial: String) {
    var actual by mutableStateOf(initial)
    var title by mutableStateOf("")
    var progress by mutableIntStateOf(0)
    var back by mutableStateOf(false)
    var forward by mutableStateOf(false)
    var loadError by mutableStateOf(false)
    var engine: EngineTab? = null
    var web: WebView? = null
    var transport: android.os.Message? = null
    fun releasePending() {
        engine?.close()
        engine = null
        web?.destroy()
        web = null
        transport?.sendToTarget()
        transport = null
    }
    val events = TabEvents(
        address = { actual = it }, progress = { progress = it },
        history = { previous, next -> back = previous; forward = next },
        error = { loadError = it }, title = { title = it })
}

@Composable
private fun BrowserPage(profile: Profile, state: BrowserTab, active: Boolean, tabCount: Int,
    save: (Profile) -> Unit, leave: () -> Unit, newTab: () -> Unit, showTabs: () -> Unit,
    closeTab: () -> Unit, popup: (android.os.Message) -> Unit) {
    val t = LocalWords.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val pageFocus = remember { FocusRequester() }
    val addressFocus = remember { FocusRequester() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var target by remember { mutableStateOf(state.initial) }
    var actual by state::actual
    var secondary by remember { mutableStateOf<EngineTab?>(null) }
    var view by remember { mutableStateOf<WebView?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var progress by state::progress
    var back by state::back
    var forward by state::forward
    var menu by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    val viewport = if (preview) profile.env.size else null
    var keyboardNavigation by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(TextFieldValue()) }
    val start = target.isEmpty()
    val favorite = actual in profile.bookmarks
    fun notice(value: String) = Toast.makeText(context, value, Toast.LENGTH_SHORT).show()
    // The first toolbar action leaves this profile. Keep initial and post-submit
    // keyboard focus on the page until the user navigates to a specific control.
    LaunchedEffect(active) {
        if (!active) { editing = false; menu = false }
        else if (start && !editing) pageFocus.requestFocus()
    }
    fun finishEditing() {
        editing = false
        keyboard?.hide()
        pageFocus.requestFocus()
    }
    fun open(url: String) {
        if (editing) finishEditing()
        if (!Address.isSite(url)) {
            notice(t("仅支持有效的 HTTPS 网址", "Enter a valid HTTPS URL"))
            return
        }
        error = null
        state.loadError = false
        actual = url
        target = url
        secondary?.load(url)
        view?.let { WebEngine.load(it, url, profile) }
    }
    fun submitAddress() {
        if (!editing) return
        val url = Address.resolve(draft.text)
        if (url == null) notice(t("请输入关键词或 HTTPS 网址", "Enter search terms or an HTTPS URL"))
        else open(url)
    }
    fun home() {
        keyboardNavigation = false
        finishEditing()
        target = ""
        actual = ""
        state.title = ""
        state.loadError = false
        error = null
        failed = false
        progress = 0
        back = false
        forward = false
    }
    fun navigateBack() {
        when {
            editing -> finishEditing()
            (back || view?.canGoBack() == true) && !failed -> secondary?.back() ?: view?.goBack()
            !start -> home()
            else -> leave()
        }
    }
    BackHandler(enabled = active) { navigateBack() }

    fun setActive(visible: Boolean) {
        secondary?.active(visible)
        view?.let {
            if (visible) { it.onResume(); back = it.canGoBack(); forward = it.canGoForward() }
            else { it.onPause(); WebEngine.flush(it) }
        }
    }
    LaunchedEffect(active, secondary, view) {
        setActive(active && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycle, active) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) setActive(false)
            if (event == Lifecycle.Event.ON_RESUME) setActive(active)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Column(Modifier.fillMaxSize().background(White).onPreviewKeyEvent { event ->
        if (!editing && !keyboardNavigation && event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Tab, Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown ->
                    keyboardNavigation = true
                else -> Unit
            }
        }
        false
    }) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            // Switching from touch to keyboard can reset focus to the first button.
            // Enter alone must never select the exit action. Touch, accessibility
            // clicks and intentional Tab/D-pad navigation remain available.
            Box(Modifier.focusProperties { canFocus = keyboardNavigation }) {
                Action(t("返回环境列表", "All profiles"), Glyph.GRID, badges[profile.color].color) { leave() }
            }
            Row(Modifier.weight(1f).background(Paper, RoundedCornerShape(16.dp))
                .heightIn(min = 46.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val trusted = !start && !editing && error == null && !state.loadError && progress == 100 && actual.startsWith("https://")
                Mark(if (trusted) Glyph.LOCK else Glyph.SEARCH, Quiet, 17)
                Spacer(Modifier.width(8.dp))
                if (!editing) {
                    Text(if (start) t("搜索或输入网址", "Search or enter URL") else actual, color = if (start) Quiet else Ink,
                        fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).semantics { contentDescription = t("地址栏", "Address bar") }
                            .clickable {
                                draft = TextFieldValue(actual, TextRange(0, actual.length))
                                keyboardNavigation = false
                                editing = true
                            }.padding(vertical = 12.dp))
                } else {
                    var hadFocus by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { addressFocus.requestFocus() }
                    BasicTextField(draft, { draft = it },
                        modifier = Modifier.weight(1f).semantics { contentDescription = t("编辑网址", "Edit address") }
                            .focusRequester(addressFocus)
                            .onPreviewKeyEvent { event ->
                                // Keep the entire key sequence in the editor. Navigate
                                // on release so key repeats cannot activate the toolbar.
                                if (event.key != Key.Enter && event.key != Key.NumPadEnter) false
                                else {
                                    if (event.type == KeyEventType.KeyUp && !event.nativeKeyEvent.isCanceled) {
                                        submitAddress()
                                    }
                                    true
                                }
                            }
                            .onFocusChanged {
                                if (it.isFocused) hadFocus = true else if (hadFocus) editing = false
                            }.padding(vertical = 12.dp),
                        textStyle = TextStyle(color = Ink, fontSize = 15.sp), singleLine = true,
                        cursorBrush = SolidColor(Accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri,
                            autoCorrectEnabled = false, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = { submitAddress() }, onDone = { submitAddress() },
                            onSearch = { submitAddress() }, onSend = { submitAddress() }
                        ),
                        decorationBox = { input ->
                            Box {
                                if (draft.text.isBlank()) Text(t("搜索或输入网址", "Search or enter URL"), color = Quiet,
                                    maxLines = 1, fontSize = 15.sp)
                                input()
                            }
                        })
                }
                if (editing) Action(t("清空地址", "Clear"), Glyph.CROSS, Quiet) { draft = TextFieldValue() }
                else if (!start) Action(if (favorite) t("移除书签", "Remove bookmark") else t("添加书签", "Add bookmark"), Glyph.STAR,
                    if (favorite) Accent else Quiet, fill = favorite) {
                    save(profile.toggleBookmark(actual))
                }
            }
            TextButton(showTabs, contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.semantics { contentDescription = t("标签页", "Tabs") }) {
                Mark(Glyph.STACK, Ink, 18)
                Spacer(Modifier.width(4.dp))
                Text("$tabCount")
            }
            Box {
                Action(t("浏览菜单", "Menu"), Glyph.MORE) { menu = true }
                DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
                    Text(profile.name, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        fontWeight = FontWeight.Bold, maxLines = 1)
                    MenuAction(t("新标签页", "New tab"), Glyph.PLUS) { menu = false; newTab() }
                    MenuAction(t("关闭标签页", "Close tab"), Glyph.CROSS) { menu = false; closeTab() }
                    if (profile.env.size != null && !start) {
                        MenuAction(if (preview) t("适应手机窗口", "Fit phone window")
                            else t("预览设定分辨率", "Preview resolution") + " · " + profile.env.size.label, Glyph.GLOBE) {
                            menu = false
                            preview = !preview
                        }
                    }
                    MenuAction(t("环境自检", "Profile check"), Glyph.SHIELD) { menu = false; open(Address.CHECK) }
                    MenuAction(t("查看书签", "Bookmarks"), Glyph.STAR) { menu = false; home() }
                    MenuAction(t("切换环境", "Switch profile"), Glyph.STACK) { menu = false; leave() }
                }
            }
        }
        if (!start && progress in 1..99 && error == null) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp))
        } else HorizontalDivider(Modifier.height(2.dp), color = Paper)
        Box(Modifier.weight(1f).fillMaxWidth().focusRequester(pageFocus).focusable(),
            contentAlignment = Alignment.Center) {
            if (start) {
                StartPage(profile, ::open) { save(profile.toggleBookmark(it)) }
            } else if (!failed && profile.env.channel != Channel.SYSTEM) {
                val tab = remember {
                    runCatching {
                        state.engine ?: OptionalEngine.create(context, profile, t.english, state.events)
                    }.onFailure { android.util.Log.e("MultiShell", "Engine startup", it) }.getOrNull()
                }
                if (tab == null) LaunchedEffect(Unit) { failed = true }
                else BrowserSurface(tab.view, viewport, start = {
                    secondary = tab
                    if (state.engine == null) tab.load(target)
                    state.engine = null
                }, release = {
                    secondary = null
                    tab.close()
                })
            } else if (!failed) {
                val web = remember { runCatching { state.web ?: WebEngine.create(context, profile) }.getOrNull() }
                if (web == null) {
                    LaunchedEffect(Unit) { failed = true }
                } else {
                    BrowserSurface(web, viewport, start = {
                        view = web
                        web.webChromeClient = object : WebChromeClient() {
                            override fun onReceivedTitle(v: WebView, title: String?) {
                                if (view === v) state.title = title.orEmpty()
                            }
                            override fun onCreateWindow(v: WebView, dialog: Boolean, gesture: Boolean,
                                message: android.os.Message): Boolean {
                                if (!gesture) return false
                                return runCatching { popup(message); true }.getOrDefault(false)
                            }
                            override fun onCloseWindow(v: WebView) { if (view === v) closeTab() }
                            override fun onProgressChanged(v: WebView, p: Int) {
                                if (view === v) progress = p
                            }
                        }
                        web.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                                val block = req.url.scheme != "https"
                                if (block && req.isForMainFrame) notice(t("已阻止非 HTTPS 链接", "Blocked a non-HTTPS link"))
                                return block
                            }
                            override fun shouldInterceptRequest(v: WebView, req: WebResourceRequest) =
                                WebEngine.checkResponse(context, req, t.english, profile)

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
                                if (req.isForMainFrame && view === v) error = t("网页无法打开，请检查网址和网络连接。", "Check the address and your connection.")
                            }
                            override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, e: SslError) {
                                handler.cancel()
                                if (view === v && e.url == actual) error = t("网站证书无效，连接已停止。", "Invalid certificate. Connection stopped.")
                            }
                            override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                                if (view === v) {
                                    view = null
                                    failed = true
                                }
                                return true
                            }
                        }
                        val message = state.transport
                        if (message != null) {
                            (message.obj as WebView.WebViewTransport).webView = web
                            state.transport = null
                            state.web = null
                            message.sendToTarget()
                        } else WebEngine.load(web, target, profile)
                    }, release = {
                        if (view === web) {
                            view = null
                            web.stopLoading()
                            WebEngine.flush(web)
                        }
                        web.destroy()
                    })
                }
            }
            if (failed || error != null || state.loadError) {
                Column(Modifier.fillMaxSize().background(Paper).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Mark(Glyph.INFO, Quiet, 34)
                    Spacer(Modifier.height(14.dp))
                    Text(if (failed) t("无法启动隔离页面，请重新打开环境。", "Could not open this isolated profile. Reopen it to retry.")
                        else error ?: t("网页或内核加载失败。", "Page or engine failed to load."), color = Quiet)
                    TextButton({ if (failed) leave() else open(actual) }) {
                        Text(if (failed) t("返回环境列表", "All profiles") else t("重试", "Retry"))
                    }
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Action(t("后退", "Back"), Glyph.BACK, enabled = !start, onClick = ::navigateBack)
            Action(t("前进", "Forward"), Glyph.FORWARD, enabled = forward && !failed) { secondary?.forward() ?: view?.goForward() }
            Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { leave() }
                .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center) {
                val badge = badges[profile.color]
                Mark(badge.icon, badge.color, 17)
                Spacer(Modifier.width(6.dp))
                Text(profile.name, fontSize = 13.sp, color = badge.color, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Action(t("刷新", "Reload"), Glyph.REFRESH, enabled = !start && !failed) { secondary?.reload() ?: view?.reload() }
            Action(t("主页", "Home"), Glyph.HOME) { if (profile.home.isBlank()) home() else open(profile.home) }
        }
    }
}

@Composable
private fun StartPage(profile: Profile, open: (String) -> Unit, removeBookmark: (String) -> Unit) {
    val t = LocalWords.current
    Column(Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        ProfileIcon(profile.color, 72)
        Spacer(Modifier.height(18.dp))
        Headline(profile.name)
        Spacer(Modifier.height(6.dp))
        Text(t.mode(profile) + t("  ·  独立存储", "  ·  Isolated storage"), color = Quiet, fontSize = 14.sp)
        Text(profile.env.channel.title, color = Quiet, fontSize = 13.sp)
        Spacer(Modifier.height(32.dp))
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(White)
            .clickable { open(Address.CHECK) }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.SHIELD, Accent, 24)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(t("环境自检", "Profile check"), fontWeight = FontWeight.Bold)
                Text(t("查看隔离标记和浏览器特征", "Inspect storage and browser settings"), fontSize = 13.sp, color = Quiet)
            }
            Mark(Glyph.FORWARD, Quiet, 18)
        }
        Spacer(Modifier.height(28.dp))
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("我的书签", "Bookmarks"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (profile.bookmarks.isEmpty()) {
                Text(t("访问网页时，点击地址栏的星标即可收藏。", "Tap the star in the address bar to bookmark a page."), color = Quiet, fontSize = 14.sp)
            }
            profile.bookmarks.forEach { url ->
                Row(Modifier.clip(RoundedCornerShape(16.dp)).background(White)
                    .clickable { open(url) }.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (url == Address.CHECK) t("环境自检", "Profile check") else url.removePrefix("https://"),
                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Action(t("移除书签", "Remove bookmark"), Glyph.STAR, Accent, fill = true) { removeBookmark(url) }
                }
            }
        }
    }
}

// Keep the AndroidView at the exact visible bounds. The native parent applies the
// same child matrix to drawing and touch dispatch, including multi-touch gestures.
@Composable
internal fun BrowserSurface(page: View, size: ScreenSize?, start: () -> Unit = {}, release: () -> Unit = {}) {
    key(page) {
        AndroidView(factory = { context ->
            PageContainer(context).apply {
                addView(page)
                start()
            }
        }, modifier = Modifier.fillMaxSize().background(Paper), update = { it.resolution = size },
            onRelease = { it.removeAllViews(); release() })
    }
}

private class PageContainer(context: Context) : FrameLayout(context) {
    var resolution: ScreenSize? = null
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        val density = resources.displayMetrics.density
        val w = resolution?.let { (it.width * density).roundToInt() } ?: width
        val h = resolution?.let { (it.height * density).roundToInt() } ?: height
        getChildAt(0)?.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val page = getChildAt(0) ?: return
        val w = page.measuredWidth
        val h = page.measuredHeight
        if (w == 0 || h == 0) return
        val scale = if (resolution == null) 1f else min(width.toFloat() / w, height.toFloat() / h)
        val x = ((width - w * scale) / 2).roundToInt()
        val y = ((height - h * scale) / 2).roundToInt()
        page.pivotX = 0f
        page.pivotY = 0f
        page.scaleX = scale
        page.scaleY = scale
        page.layout(x, y, x + w, y + h)
    }
}
