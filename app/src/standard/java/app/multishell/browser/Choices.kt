package app.multishell.browser

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun Note(value: String, warn: Boolean = false) {
    Text(value, color = if (warn) Danger else Quiet, fontSize = 13.sp, lineHeight = 19.sp)
}

@Composable
fun ChoiceRow(title: String, value: String, icon: Glyph = Glyph.FORWARD, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = open).heightIn(min = 49.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Text(value, fontSize = 14.sp, color = Accent, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        Mark(icon, Quiet, 16)
    }
}

@Composable
fun <T> Choice(title: String, current: T, options: List<T>, label: (T) -> String,
               icon: Glyph = Glyph.FORWARD, onPick: (T) -> Unit) {
    val t = LocalWords.current
    var choosing by remember { mutableStateOf(false) }
    ChoiceRow(title, label(current), icon) { choosing = true }
    if (!choosing) return
    var query by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { choosing = false }, title = { Headline(title) },
        text = {
            Column {
                if (options.size > 10) {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                        leadingIcon = { Mark(Glyph.SEARCH, Quiet, 18) },
                        placeholder = { Text(t("输入名称或代码", "Search by name or code")) },
                        singleLine = true, shape = RoundedCornerShape(16.dp))
                    Spacer(Modifier.height(8.dp))
                }
                val filtered = options.filter { label(it).contains(query.trim(), ignoreCase = true) }
                if (filtered.isEmpty()) Note(t("没有匹配项", "No matches"))
                LazyColumn(Modifier.heightIn(max = 392.dp)) {
                    items(filtered) { option ->
                        val active = current == option
                        Row(Modifier.fillMaxWidth().clickable { choosing = false; onPick(option) }
                            .heightIn(min = 50.dp).padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(label(option), Modifier.weight(1f), color = if (active) Accent else Ink,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp)
                            if (active) Mark(Glyph.CHECK, Accent, 20)
                        }
                    }
                }
            }
        }, confirmButton = { TextButton({ choosing = false }) { Text(t("取消", "Cancel")) } })
}

private val screens = listOf(
    ScreenSize(360, 800), ScreenSize(375, 812), ScreenSize(390, 844), ScreenSize(393, 852),
    ScreenSize(412, 915), ScreenSize(430, 932), ScreenSize(768, 1024), ScreenSize(1024, 768),
    ScreenSize(1280, 720), ScreenSize(1366, 768), ScreenSize(1440, 900), ScreenSize(1536, 864),
    ScreenSize(1920, 1080), ScreenSize(2560, 1440)
)

private data class City(val zh: String, val en: String, val location: Location, val zone: String, val language: String)

private val cities = listOf(
    City("北京", "Beijing", Location(39.9042, 116.4074), "Asia/Shanghai", "zh-CN"),
    City("上海", "Shanghai", Location(31.2304, 121.4737), "Asia/Shanghai", "zh-CN"),
    City("香港", "Hong Kong", Location(22.3193, 114.1694), "Asia/Hong_Kong", "zh-HK"),
    City("台北", "Taipei", Location(25.0330, 121.5654), "Asia/Taipei", "zh-TW"),
    City("新加坡", "Singapore", Location(1.3521, 103.8198), "Asia/Singapore", "en-SG"),
    City("东京", "Tokyo", Location(35.6762, 139.6503), "Asia/Tokyo", "ja-JP"),
    City("首尔", "Seoul", Location(37.5665, 126.9780), "Asia/Seoul", "ko-KR"),
    City("曼谷", "Bangkok", Location(13.7563, 100.5018), "Asia/Bangkok", "th-TH"),
    City("迪拜", "Dubai", Location(25.2048, 55.2708), "Asia/Dubai", "ar-AE"),
    City("伦敦", "London", Location(51.5074, -0.1278), "Europe/London", "en-GB"),
    City("巴黎", "Paris", Location(48.8566, 2.3522), "Europe/Paris", "fr-FR"),
    City("柏林", "Berlin", Location(52.5200, 13.4050), "Europe/Berlin", "de-DE"),
    City("纽约", "New York", Location(40.7128, -74.0060), "America/New_York", "en-US"),
    City("洛杉矶", "Los Angeles", Location(34.0522, -118.2437), "America/Los_Angeles", "en-US"),
    City("多伦多", "Toronto", Location(43.6532, -79.3832), "America/Toronto", "en-CA"),
    City("悉尼", "Sydney", Location(-33.8688, 151.2093), "Australia/Sydney", "en-AU")
)

@Composable
fun RegionChoices(env: Environment, change: (Environment) -> Unit) {
    val t = LocalWords.current
    val system = t("跟随设备", "Device default")
    val custom = t("自定义", "Custom")
    var dialog by remember { mutableStateOf("") }
    val languages = remember(env.language, env.ui, t.english) {
        val display = if (t.english) Locale.US else Locale.CHINA
        LanguageList.tags(env).associateWith { tag ->
            val locale = Locale.forLanguageTag(tag)
            locale.getDisplayName(display) + " · " + tag
        }
    }
    fun languageLabel(key: String) = when (key) {
        "" -> system
        "+" -> custom
        "APP" -> t("跟随应用", "App default")
        "WEB" -> t("跟随网页语言", "Match web language")
        else -> languages[key] ?: key
    }
    val zoneNames = cities.groupBy { it.zone }.mapValues { (_, group) -> group.joinToString(" ") { it.zh } }
    val regions = cities.distinctBy { it.zone to it.language }
    val matched = regions.indexOfFirst { it.language == env.language && it.zone == env.zone }
    Choice(t("地区模板", "Region preset"), matched, regions.indices.toList(), {
        if (it < 0) {
            if (env.zone.isBlank() && env.language.isBlank()) system else custom
        } else t(zoneNames.getValue(regions[it].zone), regions[it].en) + " · " + regions[it].language
    }) { pick ->
        if (pick >= 0) {
            val region = regions[pick]
            change(env.copy(zone = region.zone, language = region.language))
        }
    }
    Note(t("地区模板同时填写语言和时区，不会开启定位。", "Applies language and time zone without enabling location."))
    if (env.zone.isNotBlank() || env.language.isNotBlank()) {
        TextButton({ change(env.copy(zone = "", language = "")) }) { Text(t("语言和时区跟随设备", "Use device language and time zone")) }
    }
    HorizontalDivider()
    Choice(t("网页语言", "Web language"), env.language, listOf("", "+") + languages.keys,
        ::languageLabel) { if (it == "+") dialog = "language" else change(env.copy(language = it)) }
    HorizontalDivider()
    Choice(t("界面语言", "Interface"), env.ui.name, listOf("WEB", "APP", "+") + languages.keys,
        ::languageLabel) { if (it == "+") dialog = "interface" else change(env.copy(ui = UiLanguage.read(it))) }
    val active = env.ui.resolve(env.language, t.tag)
    val locale = Locale.forLanguageTag(active)
    Note(if (BrowserText.supports(active)) {
        t("浏览器和自检页使用", "Browser and checks use ") +
            locale.getDisplayName(if (t.english) Locale.US else Locale.CHINA) + t("。", ".")
    } else t("此语言暂无内置翻译，浏览器与自检文案将使用英语。", "No translation for this locale yet. Browser and check labels use English."), !BrowserText.supports(active))
    HorizontalDivider()
    Choice(t("时区", "Time zone"), env.zone,
        (listOf("", "UTC") + zoneNames.keys + Environment.zones).distinct(), {
            if (it.isEmpty()) system else if (!t.english && it in zoneNames) zoneNames[it] + " · " + it else it
        }) { change(env.copy(zone = it)) }
    HorizontalDivider()
    val place = env.location
    val city = cities.indexOfFirst { it.location == place }
    Choice(t("地理位置", "Location"), if (place == null) -2 else city,
        listOf(-2, -1) + cities.indices, {
            when (it) {
                -2 -> t("禁止访问", "Blocked")
                -1 -> custom
                else -> t(cities[it].zh, cities[it].en)
            }
        }) {
        when (it) {
            -2 -> change(env.copy(location = null))
            -1 -> dialog = "location"
            else -> change(env.copy(location = cities[it].location))
        }
    }
    if (place != null) Note("WGS84  " + place.latitude + ", " + place.longitude + "\n" +
        t("请求定位的网页可读取以上模拟坐标。请勿填写私人地址。", "Sites requesting location can read these simulated coordinates. Avoid private addresses."))
    if (city >= 0 && (env.language != cities[city].language || env.zone != cities[city].zone)) {
        val region = cities[city]
        TextButton({ change(env.copy(zone = region.zone, language = region.language)) }) {
            Text(t("使用此城市的语言和时区", "Apply this city's language and time zone"))
        }
    }
    HorizontalDivider()
    Choice(t("分辨率", "Resolution"), env.size?.label.orEmpty(), listOf("", "+") + screens.map { it.label },
        { when (it) { "" -> system; "+" -> custom; else -> it } }) { pick ->
        if (pick == "+") dialog = "screen" else change(env.copy(size = screens.find { it.label == pick }))
    }
    Note(t("网页默认铺满手机窗口。可在浏览菜单中预览所选 CSS 分辨率。", "Pages fill your window. Use the browser menu to preview the selected CSS resolution."))
    if (dialog.isNotEmpty()) InputDialog(dialog, env, { dialog = "" }) { change(it); dialog = "" }
}

@Composable
private fun InputDialog(kind: String, env: Environment, dismiss: () -> Unit, save: (Environment) -> Unit) {
    val t = LocalWords.current
    val geo = kind == "location"
    val ui = kind == "interface"
    val lang = kind == "language" || ui
    var a by remember { mutableStateOf(when {
        ui -> env.ui.name.takeUnless { it == "WEB" || it == "APP" }.orEmpty()
        lang -> env.language
        geo -> env.location?.latitude?.toString().orEmpty()
        else -> env.size?.width?.toString().orEmpty()
    }) }
    var b by remember { mutableStateOf(if (geo) env.location?.longitude?.toString().orEmpty()
        else env.size?.height?.toString().orEmpty()) }
    val updated = when {
        ui -> env.copy(ui = UiLanguage.read(a.trim()))
        lang -> env.copy(language = a.trim())
        geo -> env.copy(location = Location(a.toDoubleOrNull() ?: Double.NaN, b.toDoubleOrNull() ?: Double.NaN))
        else -> env.copy(size = ScreenSize(a.toIntOrNull() ?: 0, b.toIntOrNull() ?: 0))
    }
    val valid = when {
        lang -> a.trim() !in setOf("WEB","APP") && Environment.validLanguage(a.trim())
        geo -> updated.location!!.valid()
        else -> updated.size!!.valid()
    }
    AlertDialog(onDismissRequest = dismiss, title = { Headline(when {
        ui -> t("自定义界面语言", "Custom interface language")
        lang -> t("自定义网页语言", "Web language")
        geo -> t("自定义坐标", "Coordinates")
        else -> t("自定义分辨率", "Custom resolution")
    }) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val keyboard = KeyboardOptions(keyboardType = if (lang || geo) KeyboardType.Ascii else KeyboardType.Number)
            OutlinedTextField(a, { a = it.take(32) }, singleLine = true, keyboardOptions = keyboard,
                label = { Text(when { lang -> "BCP 47 · en-US"; geo -> t("纬度", "Latitude"); else -> t("宽", "Width") }) })
            if (!lang) OutlinedTextField(b, { b = it.take(24) }, singleLine = true, keyboardOptions = keyboard,
                label = { Text(if (geo) t("经度", "Longitude") else t("高", "Height")) })
            if (!valid) Note(when {
                lang -> t("例如 zh-CN、en-GB", "For example, zh-CN or en-GB")
                geo -> t("纬度 ±90，经度 ±180", "Latitude ±90, longitude ±180")
                else -> t("宽高 280–2560，总像素最多 4096000", "280–2560 per side, up to 4,096,000 pixels")
            })
        }
    }, confirmButton = { TextButton({ save(updated) }, enabled = valid) { Text(t("确定", "Apply")) } },
        dismissButton = { TextButton(dismiss) { Text(t("取消", "Cancel")) } })
}
