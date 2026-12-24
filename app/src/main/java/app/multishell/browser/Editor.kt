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
    var draft by remember { mutableStateOf(initial) }
    var warn by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val existing = library.profiles.any { it.id == initial.id }
    val focus = LocalFocusManager.current
    val leave = { if (draft == initial) close() else discard = true }
    BackHandler { leave() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Action("返回", Glyph.LEFT, onClick = leave)
            Spacer(Modifier.width(4.dp))
            Headline(if (existing) "编辑环境" else "新建环境")
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Group("基本信息") {
                Field(draft.name, "环境名称", "例如：个人空间", KeyboardType.Text) {
                    draft = draft.copy(name = it.take(24))
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    badges.forEachIndexed { index, badge ->
                        val active = draft.color == index
                        Box(Modifier.size(49.dp).clip(RoundedCornerShape(15.dp))
                            .background(if (active) badge.color else badge.color.copy(.1f))
                            .semantics { contentDescription = badge.label }
                            .selectable(active, onClick = { draft = draft.copy(color = index) }),
                            contentAlignment = Alignment.Center) {
                            Mark(badge.icon, if (active) White else badge.color, 24)
                        }
                    }
                }
                Field(draft.home, "主页（选填）", "留空时显示起始页", KeyboardType.Uri) {
                    draft = draft.copy(home = it)
                }
            }
            Group("浏览器特征") {
                Row(Modifier.fillMaxWidth().background(Paper, RoundedCornerShape(14.dp)).padding(4.dp)) {
                    AgentMode.entries.forEach { mode ->
                        val active = draft.mode == mode
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                            .background(if (active) Accent else Color.Transparent)
                            .selectable(active, onClick = { draft = draft.copy(mode = mode) })
                            .heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                            Text(mode.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = if (active) White else Quiet)
                        }
                    }
                }
                if (draft.mode == AgentMode.CUSTOM) {
                    Field(draft.customAgent, "User-Agent", "输入完整的 UA 字符串", KeyboardType.Ascii) {
                        draft = draft.copy(customAgent = it)
                    }
                }
                Text(when (draft.mode) {
                    AgentMode.MOBILE -> "使用当前设备的 WebView 默认标识。"
                    AgentMode.DESKTOP -> "使用桌面版浏览器标识，按网页宽度缩放。"
                    AgentMode.CUSTOM -> "只修改浏览器标识，不改变系统和硬件信息。"
                }, color = Quiet, fontSize = 13.sp, lineHeight = 19.sp)
            }
            Group("网站权限") {
                Toggle("JavaScript", "多数网站需要运行脚本", draft.javaScript) { draft = draft.copy(javaScript = it) }
                HorizontalDivider()
                Toggle("第三方 Cookie", "部分跨站登录需要开启", draft.thirdParty) { draft = draft.copy(thirdParty = it) }
            }
            Spacer(Modifier.height(2.dp))
        }
        Column(Modifier.padding(18.dp)) {
            val problem = library.validate(draft)
            if (warn && problem != null) Text(problem, color = Danger, fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 8.dp))
            Primary(if (existing) "保存更改" else "创建环境", Glyph.CHECK) {
                focus.clearFocus()
                warn = true
                if (problem == null) save(draft.copy(name = draft.name.trim(),
                    home = Address.site(draft.home).orEmpty(), customAgent = draft.customAgent.trim()))
            }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false },
        title = { Text("放弃未保存的更改？") },
        confirmButton = { TextButton(close) { Text("放弃", color = Danger) } },
        dismissButton = { TextButton({ discard = false }) { Text("继续编辑") } })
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
