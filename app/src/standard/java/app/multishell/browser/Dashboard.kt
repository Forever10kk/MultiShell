package app.multishell.browser

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Dashboard(library: Library, supported: Boolean, toggleLanguage: () -> Unit,
              manage: () -> Unit, launch: (Profile, Boolean) -> Unit,
              edit: (Profile) -> Unit, remove: (Profile, Boolean) -> Unit) {
    val t = LocalWords.current
    var info by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Profile?>(null) }
    var reset by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val matches = library.profiles.filter { it.name.contains(filter.trim(), true) }
    val closeSearch = { search = false; filter = "" }
    BackHandler(search) { closeSearch() }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 17.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Brand()
            Spacer(Modifier.weight(1f))
            TextButton(toggleLanguage, contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.widthIn(min = 38.dp)) { Text(t("EN", "中"), color = Quiet) }
            Action(t("内核管理", "Browser engines"), Glyph.STACK, Accent, onClick = manage)
            Action(t("关于与兼容性", "About"), Glyph.INFO, Quiet) { info = true }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp)) {
            if (!supported && !OptionalEngine.available) item {
                Text(t("当前系统 WebView 不支持多环境隔离。请先更新 Android System WebView，再重新打开应用。", "System WebView lacks isolation. Update it or download Gecko."),
                    color = Danger, modifier = Modifier.padding(bottom = 8.dp))
            }
            val featured = library.featured
            if (!search && featured != null) item {
                LaunchCard(featured, library.recent != null) { launch(featured, false) }
            }
            item {
                if (!search) {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Headline(t("全部环境", "Profiles"))
                        Spacer(Modifier.width(9.dp))
                        Text(library.profiles.size.toString(), color = Accent, fontSize = 13.sp,
                            fontWeight = FontWeight.Bold, modifier = Modifier.background(
                                Color(0xFFE8E7FF), RoundedCornerShape(9.dp)).padding(horizontal = 9.dp, vertical = 2.dp))
                        Spacer(Modifier.weight(1f))
                        Action(t("搜索环境", "Search profiles"), Glyph.SEARCH) { search = true }
                    }
                } else {
                    OutlinedTextField(filter, { filter = it }, singleLine = true,
                        placeholder = { Text(t("搜索环境名称", "Search profiles")) },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        leadingIcon = { Mark(Glyph.SEARCH, Quiet) },
                        trailingIcon = { Action(t("关闭搜索", "Close search"), Glyph.CROSS, onClick = closeSearch) },
                        shape = RoundedCornerShape(18.dp))
                    LaunchedEffect(Unit) { focus.requestFocus() }
                }
            }
            if (matches.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    ProfileIcon(5, 64)
                    Spacer(Modifier.height(16.dp))
                    Text(if (search) t("没有匹配的环境", "No profiles found") else t("新建一个环境，开始独立浏览", "Create a profile to start browsing"), color = Quiet)
                }
            }
            items(matches, key = { it.id }) { profile ->
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(White)
                    .combinedClickable(onClick = { launch(profile, false) }, onLongClick = { menu = true }).padding(start = 16.dp, end = 6.dp, top = 17.dp, bottom = 17.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    ProfileIcon(profile.color)
                    Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                        Text(profile.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            overflow = TextOverflow.Ellipsis, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        val channel = profile.env.channel
                        val engine = when (channel.family) {
                            Family.WEBVIEW -> "WebView"
                            Family.FIREFOX -> "Firefox " + channel.version.substringBefore('.')
                            Family.CHROMIUM -> "Chromium " + channel.version.substringBefore('.')
                        }
                        Text(t.mode(profile) + " · " + engine, color = Quiet,
                            fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Action(profile.name + t("的环境自检", " profile check"), Glyph.SHIELD, Accent) { launch(profile, true) }
                    Box {
                        Action(profile.name + t("的更多操作", " options"), Glyph.MORE, Quiet) { menu = true }
                        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(18.dp)) {
                            fun close() { menu = false }
                            MenuAction(t("编辑环境", "Edit profile"), Glyph.EDIT) { close(); edit(profile) }
                            MenuAction(t("环境自检", "Profile check"), Glyph.SHIELD) { close(); launch(profile, true) }
                            MenuAction(t("复制配置", "Copy settings"), Glyph.COPY) {
                                close()
                                edit(profile.copy(id = java.util.UUID.randomUUID().toString(),
                                    name = profile.name.take(18) + t(" 副本", " copy"), bookmarks = emptyList()))
                            }
                            MenuAction(t("清除网站数据", "Clear site data"), Glyph.REFRESH) { close(); reset = true; pending = profile }
                            MenuAction(t("删除环境", "Delete profile"), Glyph.TRASH, Danger) { close(); reset = false; pending = profile }
                        }
                    }
                }
            }
            if (!search && matches.isNotEmpty()) item {
                Row(Modifier.fillMaxWidth().padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center) {
                    Mark(Glyph.SHIELD, Quiet, 16)
                    Spacer(Modifier.width(6.dp))
                    Text(t("退出环境后保留登录状态和网站数据，各环境独立存储", "Logins and site data stay after exit. Each profile has separate storage."), color = Quiet, fontSize = 12.sp)
                }
            }
        }
        Box(Modifier.padding(vertical = 16.dp)) {
            Primary(t("新建环境", "New profile"), Glyph.PLUS) {
                edit(library.newProfile(library.profiles.size % badges.size))
            }
        }
    }
    pending?.let { profile ->
        val verb = if (reset) t("清除网站数据", "Clear site data") else t("删除环境", "Delete profile")
        AlertDialog(onDismissRequest = { pending = null }, title = { Text(verb) },
            text = { Text(profile.name + t(" 的登录状态和网站数据将被清除。", " will lose website data and logins. ") +
                if (reset) t("环境配置和书签会保留。", "Settings and bookmarks will stay.")
                else t("配置和书签也将删除。此操作无法撤销。", "Settings and bookmarks will also be permanently deleted.")) },
            confirmButton = { TextButton({ pending = null; remove(profile, reset) }) { Text(t("确认", "Confirm · ") + verb, color = Danger) } },
            dismissButton = { TextButton({ pending = null }) { Text(t("取消", "Cancel")) } })
    }
    if (info) AlertDialog(onDismissRequest = { info = false }, title = { Brand() },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("MultiShell " + BuildConfig.VERSION_NAME + "  ·  Android " + android.os.Build.VERSION.RELEASE)
                Text("WebView " + (WebEngine.provider()?.versionName ?: t("不可用", "Unavailable")))
                Text(if (supported) t("当前内核支持多环境隔离", "WebView profiles supported") else t("请更新 Android System WebView", "Update Android System WebView"), color = if (supported) Accent else Danger)
                Text(t("每个环境使用独立的持久存储。退出或重启应用后保留登录状态、缓存和网站数据。可在环境菜单中手动清除网站数据。点盾牌可自检。", "Each profile has separate persistent storage. Logins, cache and site data stay after exit or app restart. Use the profile menu to clear site data manually. Tap the shield to run checks."))
                Text(t("页面模拟不改变手机系统、GPU 或网络 IP。仅支持 HTTPS，搜索词会发送至必应。",
                    "Simulations do not change your OS, GPU or IP. HTTPS only. Searches are sent to Bing."))
                TextButton({ info = false; manage() }) { Text(t("内核管理", "Browser engines")) }
            }
        }, confirmButton = { TextButton({ info = false }) { Text(t("知道了", "OK")) } })
}

@Composable
private fun LaunchCard(profile: Profile, recent: Boolean, start: () -> Unit) {
    val t = LocalWords.current
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF3732B6), Color(0xFF5751E8), Color(0xFF827BFC))))) {
        val art = (maxWidth * .47f).coerceAtMost(196.dp)
        LayerArt(Modifier.size(art).align(Alignment.CenterEnd))
        Column(Modifier.fillMaxWidth().padding(start = 22.dp, top = 22.dp, bottom = 22.dp,
            end = art - 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mark(Glyph.STACK, Color(0xFFDDDDFF), 16)
                Spacer(Modifier.width(6.dp))
                Text(if (recent) t("最近使用", "Recent") else t("快捷启动", "Quick start"), fontSize = 13.sp, color = Color(0xFFE6E6FF))
            }
            Spacer(Modifier.height(10.dp))
            Text(profile.name, color = White, fontWeight = FontWeight.Bold, fontSize = 26.sp,
                lineHeight = 34.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.clip(RoundedCornerShape(15.dp)).background(White).clickable(onClick = start)
                .heightIn(min = 46.dp).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("开始浏览", "Browse"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Accent)
                Spacer(Modifier.width(9.dp))
                Mark(Glyph.NEXT, Accent, 18)
            }
        }
    }
}
