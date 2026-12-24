package app.multishell.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Editor(initial: Profile, library: Library, close: () -> Unit, save: (Profile) -> Unit) {
    val t = LocalWords.current
    var manager by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf(initial) }
    val env = draft.env
    fun update(value: Environment) { draft = draft.copy(env = value) }
    var warn by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val existing = library.profiles.any { it.id == initial.id }
    val focus = LocalFocusManager.current
    val leave = { if (draft == initial) close() else discard = true }
    if (manager) {
        Engines { manager = false }
        return
    }
    BackHandler { leave() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Action(t("返回", "Back"), Glyph.LEFT, onClick = leave)
            Spacer(Modifier.width(4.dp))
            Headline(if (existing) t("编辑环境", "Edit profile") else t("新建环境", "New profile"))
        }
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 14.dp)
            .background(Color(0xFFE8EAF3), RoundedCornerShape(15.dp)).padding(4.dp)) {
            listOf(t("基本设置", "General"), t("地区与显示", "Region"), t("隐私与图形", "Privacy"))
                .forEachIndexed { i, title ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (tab == i) White else Color.Transparent)
                        .selectable(tab == i, onClick = { focus.clearFocus(); tab = i })
                        .heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                        Text(title, color = if (tab == i) Accent else Quiet,
                            fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
        }
        val scroll = key(tab) { rememberScrollState() }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (tab == 0) {
            Group(t("基本信息", "Profile")) {
                Field(draft.name, t("环境名称", "Profile name"), t("例如个人空间", "Personal"), KeyboardType.Text) {
                    draft = draft.copy(name = it.take(24))
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    badges.forEachIndexed { index, badge ->
                        val active = draft.color == index
                        Box(Modifier.size(49.dp).clip(RoundedCornerShape(15.dp))
                            .background(if (active) badge.color else badge.color.copy(.1f))
                            .semantics { contentDescription = t(badge.label, badge.icon.name) }
                            .selectable(active, onClick = { draft = draft.copy(color = index) }),
                            contentAlignment = Alignment.Center) {
                            Mark(badge.icon, if (active) White else badge.color, 24)
                        }
                    }
                }
                Field(draft.home, t("主页（选填）", "Home URL (optional)"), t("留空时显示起始页", "Leave blank for the start page"), KeyboardType.Uri) {
                    draft = draft.copy(home = it)
                }
            }
            Group(t("浏览器特征", "Browser")) {
                Choice(t("浏览器内核", "Engine"), env.channel, Channel.entries, {
                    it.title + if (it == Channel.GECKO && !OptionalEngine.available) t(" · 需下载", " · Download") else ""
                }) { update(env.copy(channel = it)) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Note(if (env.channel == Channel.SYSTEM) WebEngine.provider()?.versionName ?: t("系统内核不可用", "Unavailable")
                            else if (OptionalEngine.available) "GeckoView 162"
                            else t("需先安装扩展包", "Extension required"))
                    }
                    TextButton({ manager = true }) { Text(t("内核管理", "Manage engines")) }
                }
                if (env.channel == Channel.GECKO) Note(t("不同内核的网站数据独立。切回原内核即可使用原来的登录状态。",
                    "Engines keep separate site data. Switch back to access the original session."))
                HorizontalDivider()
                Choice(t("操作系统", "Operating system"), env.platform, Platform.entries, {
                    if (it == Platform.DEVICE) t("设备默认", "Device default") else it.title
                }) {
                    draft = draft.copy(env = env.copy(platform = it),
                        mode = if (it.mobile) AgentMode.MOBILE else AgentMode.DESKTOP)
                }
                Choice("User-Agent", draft.mode, if (env.platform == Platform.DEVICE) AgentMode.entries
                    else listOf(if (env.platform.mobile) AgentMode.MOBILE else AgentMode.DESKTOP, AgentMode.CUSTOM),
                    { mode ->
                        when (mode) {
                            AgentMode.CUSTOM -> t("自定义 UA", "Custom UA")
                            AgentMode.MOBILE -> t("手机模式", "Mobile")
                            AgentMode.DESKTOP -> t("桌面模式", "Desktop")
                        }
                    }) { draft = draft.copy(mode = it) }
                if (draft.mode == AgentMode.CUSTOM) {
                    Field(draft.customAgent, "User-Agent", t("输入完整 UA", "Full user agent"), KeyboardType.Ascii) {
                        draft = draft.copy(customAgent = it)
                    }
                }
                Note(t("系统预设调整网页看到的标识和布局，不会安装其他操作系统。",
                    "Presets adjust web identifiers and layout. The device still runs Android."))
            }
            } else if (tab == 1) {
                Group(t("地区与显示", "Region & display")) { RegionChoices(env, ::update) }
                Group(t("语言设置", "Languages")) {
                    Note(t("网页语言用于网页脚本和从地址栏发起的请求。界面语言只改变此环境的浏览器控件及自检页。首页右上角可以切换应用语言。",
                        "Web language applies to page scripts and address bar requests. Interface language applies to this profile’s browser controls and checks. Switch the app language on the dashboard."))
                }
            } else {
                Group(t("实时通信与图形", "Communication & graphics")) {
                    Choice("WebRTC", env.rtc, Rtc.entries, {
                        when (it) {
                            Rtc.DEFAULT -> t("内核默认", "Default")
                            Rtc.RELAY -> t("仅中继", "Relay only")
                            Rtc.OFF -> t("禁用", "Disabled")
                        }
                    }) { update(env.copy(rtc = it)) }
                    if (env.rtc == Rtc.RELAY) Note(t("仅允许页面通过 TURN 中继建立连接，网站未配置中继时通话可能失败。",
                        "Requires a TURN relay provided by the site. Some calls may fail."))
                    HorizontalDivider()
                    Choice("WebGL", env.graphics, Graphics.entries, {
                        when (it) {
                            Graphics.DEFAULT -> t("内核默认", "Default")
                            Graphics.WEBGL1 -> t("仅 WebGL 1", "WebGL 1 only")
                            Graphics.OFF -> t("禁用", "Disabled")
                            Graphics.CUSTOM -> t("自定义标识", "Custom labels")
                        }
                    }) { update(env.copy(graphics = it)) }
                    if (env.graphics == Graphics.CUSTOM) {
                        Field(env.vendor, t("厂商", "Vendor"), "WebGL vendor", KeyboardType.Text) {
                            update(env.copy(vendor = it))
                        }
                        Field(env.renderer, t("渲染器", "Renderer"), "WebGL renderer", KeyboardType.Text) {
                            update(env.copy(renderer = it))
                        }
                        Note(t("只修改网页读取的厂商及渲染器文本，绘图仍使用实际 GPU。",
                            "Changes the reported vendor and renderer only. Drawing still uses your GPU."))
                    }
                    Note(t("这些选项作用于页面脚本，无法限制所有后台线程或网络连接。",
                        "These settings apply to page scripts. They cannot control all workers or network traffic."))
                }
                Group(t("网站权限", "Site permissions")) {
                    Toggle("JavaScript", t("多数网站需要运行脚本", "Required by most sites"), draft.javaScript) {
                        draft = draft.copy(javaScript = it)
                    }
                    HorizontalDivider()
                    Toggle(t("第三方 Cookie", "Third-party cookies"), t("部分跨站登录需要开启", "For some cross-site logins"), draft.thirdParty) {
                        draft = draft.copy(thirdParty = it)
                    }
                }
            }
            if (!draft.javaScript && env.requiresScript) Note(t("JavaScript 已关闭。页面脚本模拟和自检将暂停。",
                "JavaScript is off. Page simulations and checks are inactive."), true)
            Spacer(Modifier.height(2.dp))
        }
        Column(Modifier.padding(18.dp)) {
            val problem = library.validate(draft)
            if (warn && problem != null) Text(if (t.english) when {
                draft.name.isBlank() -> "Please enter a profile name."
                draft.home.isNotBlank() && Address.site(draft.home) == null -> "Use a valid HTTPS home URL."
                draft.env.validate() != null -> "Check the custom settings on the Privacy tab."
                draft.mode == AgentMode.CUSTOM && (draft.customAgent.isBlank() || draft.customAgent.length > 512 || draft.customAgent.any { it !in ' '..'~' }) -> "Enter a valid ASCII user agent (1–512 characters)."
                else -> "This profile name is already in use."
            } else problem, color = Danger, fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 8.dp))
            Primary(if (existing) t("保存更改", "Save changes") else t("创建环境", "Create profile"), Glyph.CHECK) {
                focus.clearFocus()
                warn = true
                if (problem == null) save(draft.copy(name = draft.name.trim(),
                    home = Address.site(draft.home).orEmpty(), customAgent = draft.customAgent.trim()))
            }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false },
        title = { Text(t("放弃未保存的更改？", "Discard changes?")) },
        confirmButton = { TextButton(close) { Text(t("放弃", "Discard"), color = Danger) } },
        dismissButton = { TextButton({ discard = false }) { Text(t("继续编辑", "Keep editing")) } })
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(White, RoundedCornerShape(22.dp)).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun Field(value: String, label: String, hint: String, type: KeyboardType, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(label) }, placeholder = { Text(hint, fontSize = 14.sp) },
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color(0xFFD7DAE7)))
}

@Composable
private fun Toggle(name: String, hint: String, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(hint, color = Quiet, fontSize = 13.sp)
        }
        Switch(enabled, change)
    }
}
