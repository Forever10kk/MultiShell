package app.multishell.browser

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun DeviceEditor(profile: Profile, change: (Profile) -> Unit) {
    val t = LocalWords.current
    val env = profile.env
    val settings = env.device
    fun set(next: DeviceSettings) = change(profile.copy(env = env.copy(device = next)))
    val selected = DevicePreset.entries.find { it.matches(profile) }
    var choosing by remember { mutableStateOf(false) }
    val default = t("内核默认", "Default")
    val size = env.size?.label ?: t("跟随设备", "Device screen")
    val title = selected?.agent?.label ?: t.mode(profile)
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF3834AD), Accent, Color(0xFF715BF1))),
        RoundedCornerShape(21.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(if (profile.desktop) Glyph.DESKTOP else Glyph.PHONE, White, 24)
            Spacer(Modifier.width(10.dp))
            Text(title, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2)
        }
        Spacer(Modifier.height(10.dp))
        Text(listOfNotNull(size, settings.threads?.let { "$it " + t("线程", "threads") },
            settings.memory?.let { "$it GB" }, settings.ratio?.let { "${it}×" }).joinToString("  ·  "),
            color = Color(0xFFF0EEFF), fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(White)
            .clickable { choosing = true }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.GRID, Accent, 19)
            Spacer(Modifier.width(9.dp))
            Text(t("选择设备模板", "Choose a device preset"), Modifier.weight(1f), color = Accent,
                fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Mark(Glyph.FORWARD, Accent, 18)
        }
    }
    if (choosing) AlertDialog(onDismissRequest = { choosing = false },
        title = { Headline(t("设备模板", "Device presets")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Note(t("同时设置系统、UA、分辨率和下方四项参数。模板值用于网页测试，可单独微调。",
                    "Applies OS, UA, screen and the four hardware options. Values are editable test examples."))
                Spacer(Modifier.height(10.dp))
                DevicePreset.entries.forEach { item ->
                    Row(Modifier.fillMaxWidth().clickable { change(item.applyTo(profile)); choosing = false }
                        .heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
                        Mark(if (item.agent.platform?.mobile == true) Glyph.PHONE else Glyph.DESKTOP, Accent, 21)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.agent.label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Note(item.size.label + "  ·  " + item.threads + t(" 线程", " threads"))
                        }
                        if (selected == item) Mark(Glyph.CHECK, Accent, 19)
                    }
                }
            }
        }, confirmButton = { TextButton({ choosing = false }) { Text(t("取消", "Cancel")) } })

    Group(t("硬件参数", "Hardware")) {
        Choice(t("CPU 线程数", "CPU threads"), settings.threads, listOf(null) + DeviceSettings.cpuChoices,
            { it?.toString() ?: default }) { set(settings.copy(threads = it)) }
        HorizontalDivider()
        Choice(t("设备内存", "Device memory"), settings.memory, listOf(null) + DeviceSettings.ramChoices,
            { if (it == null) default else "$it GB" }) { set(settings.copy(memory = it)) }
        HorizontalDivider()
        Choice(t("最大触控点", "Max touch points"), settings.touch, listOf(null) + DeviceSettings.touchChoices,
            { it?.toString() ?: default }) { set(settings.copy(touch = it)) }
        HorizontalDivider()
        Choice(t("设备像素比", "Pixel ratio"), settings.ratio, listOf(null) + DeviceSettings.ratioChoices,
            { if (it == null) default else "${it}×" }) { set(settings.copy(ratio = it)) }
        Note(t("修改网页通过脚本读取的数值。手机性能、窗口大小和触摸坐标保持原样。",
            "Changes values read by page scripts. CPU performance, window size and touch coordinates stay the same."))
        TextButton({ set(settings.copy(threads = null, memory = null, touch = null, ratio = null)) }) {
            Text(t("恢复四项硬件默认值", "Reset hardware values"))
        }
    }
    Group(t("特征读取权限", "Page access")) {
        Toggle("Do Not Track", t("向网页脚本返回 DNT 1，不改请求头", "Report DNT 1 to scripts only"), settings.doNotTrack) {
            set(settings.copy(doNotTrack = it))
        }
        HorizontalDivider()
        Toggle(t("限制 Canvas 读取", "Restrict Canvas readback"), t("阻止常用像素读取和图片导出接口", "Block common pixel reads and exports"), settings.blockCanvasRead) {
            set(settings.copy(blockCanvasRead = it))
        }
        HorizontalDivider()
        Toggle(t("禁用离线音频", "Disable offline audio"), t("禁用 OfflineAudioContext", "Disable OfflineAudioContext"), settings.blockOfflineAudio) {
            set(settings.copy(blockOfflineAudio = it))
        }
        HorizontalDivider()
        Toggle(t("隐藏媒体设备列表", "Hide media device list"), t("网页枚举设备时返回空列表", "Report an empty device list"), settings.hideMedia) {
            set(settings.copy(hideMedia = it))
        }
        Note(t("限制读取可能影响图片编辑、音频处理或视频通话。", "Restrictions may affect photo editing, audio tools or video calls."))
    }
}

@Composable
internal fun ProfileSummary(profile: Profile, dismiss: () -> Unit) {
    val t = LocalWords.current
    val env = profile.env
    val d = env.device
    val default = t("内核默认", "Default")
    val blocked = t("禁止", "Blocked")
    val ua = if (profile.mode == AgentMode.CUSTOM) profile.customAgent else if (env.platform == Platform.DEVICE)
        t.mode(profile) else profile.device
    val rows = listOf(
        t("内核", "Engine") to env.channel.title,
        t("操作系统", "OS") to t.mode(profile),
        t("UA 设备标识", "UA device") to ua,
        t("屏幕尺寸", "Screen") to (env.size?.label ?: default),
        t("CPU 线程", "CPU threads") to (d.threads?.toString() ?: default),
        t("内存", "Memory") to (d.memory?.let { "$it GB" } ?: default),
        t("触控点", "Touch points") to (d.touch?.toString() ?: default),
        t("像素比", "Pixel ratio") to (d.ratio?.toString() ?: default),
        t("网页语言", "Language") to env.language.ifBlank { default },
        t("界面语言", "Interface") to env.ui.resolve(env.language, t.tag),
        t("时区", "Time zone") to env.zone.ifBlank { default },
        t("位置", "Position") to (env.location?.let { "${it.latitude}, ${it.longitude}" } ?: blocked),
        "WebRTC" to when (env.rtc) { Rtc.DEFAULT -> default; Rtc.OFF -> blocked; Rtc.RELAY -> t("仅中继", "Relay only") },
        "WebGL" to when (env.graphics) { Graphics.DEFAULT -> default; Graphics.OFF -> blocked
            Graphics.WEBGL1 -> "WebGL 1"; Graphics.CUSTOM -> env.vendor + " · " + env.renderer },
        "DNT" to (if (d.doNotTrack) "1" else default),
        "Canvas" to (if (d.blockCanvasRead) blocked else default),
        "Offline Audio" to (if (d.blockOfflineAudio) blocked else default),
        t("媒体设备", "Media devices") to (if (d.hideMedia) t("隐藏", "Hidden") else default),
        "Local Storage" to (if (d.blockLocal) blocked else default),
        "IndexedDB" to (if (d.blockDatabase) blocked else default)
    )
    AlertDialog(onDismissRequest = dismiss, title = { Headline(t("特征摘要", "Profile summary")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!profile.javaScript) Note(t("JavaScript 已关闭，网页模拟和自检已暂停。", "JavaScript is disabled. Checks are unavailable."), true)
                rows.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Text(label, Modifier.weight(.44f), color = Quiet, fontSize = 14.sp)
                        Text(value, Modifier.weight(.56f), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    HorizontalDivider(color = Edge)
                }
            }
        }, confirmButton = { TextButton(dismiss) { Text(t("完成", "Done")) } })
}
