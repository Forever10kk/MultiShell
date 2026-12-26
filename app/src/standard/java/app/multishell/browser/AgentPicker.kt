package app.multishell.browser

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private fun AgentMode.title(t: Words) = when (this) {
    AgentMode.CUSTOM -> t("已保存的 UA", "Saved UA")
    AgentMode.AUTO -> t("自动匹配", "Automatic")
    AgentMode.MOBILE -> t("手机模式", "Mobile")
    AgentMode.DESKTOP -> t("桌面模式", "Desktop")
    else -> label
}

private fun String.searchKey() = lowercase().filter { it.isLetterOrDigit() || it == '+' }

// Also index localized brand names and model codes, e.g. 三星 S25, Xiaomi15,
// SM-S938B and sms938b. The raw UA of a legacy profile never appears in search.
private fun AgentMode.searchText(t: Words): String {
    val model = label.substringBefore(" · ")
    val short = brand?.let { model.removePrefix(it.title).trim() } ?: model
    return listOfNotNull(title(t), modelCode, brand?.title, brand?.chinese, short,
        platform?.title, label.replace("+", " Plus")).joinToString(" ").searchKey()
}

@Composable
fun AgentPicker(profile: Profile, choose: (AgentMode) -> Unit) {
    val t = LocalWords.current
    val current = profile.mode
    var open by remember { mutableStateOf(false) }
    ChoiceRow("User-Agent", current.title(t)) { open = true }
    if (!open) return
    val options = remember(current, profile.customAgent, t.tag) {
        val available = AgentMode.choices(profile.customAgent)
        // Keep the current choice, common phones and system presets easy to reach.
        val favorites = listOf(current, AgentMode.AUTO, AgentMode.PIXEL, AgentMode.GALAXY,
            AgentMode.XIAOMI_15_ULTRA, AgentMode.GALAXY_S25_ULTRA, AgentMode.PIXEL_10_PRO,
            AgentMode.REDMI_K80_PRO, AgentMode.OPPO_FIND_X8_PRO, AgentMode.VIVO_X200_PRO)
        (favorites + available).distinct().associateWith { it.searchText(t) }
    }
    val filters = listOf(t("全部", "All"), t("通用", "General")) +
        PhoneBrand.entries.map { t(it.chinese, it.title) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    val results = remember(query, filter, options) {
        val words = query.trim().split(Regex("\\s+")).map { it.searchKey() }
        options.filter { (mode, text) ->
            val matchesBrand = when (filter) {
                0 -> true
                1 -> mode.brand == null
                else -> mode.brand == PhoneBrand.entries[filter - 2]
            }
            matchesBrand && words.all { it in text }
        }.keys.toList()
    }
    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Action(t("返回", "Back"), Glyph.LEFT) { open = false }
                    Headline("User-Agent", Modifier.weight(1f))
                    val n = results.size
                    Text(t("$n 项", "$n options"), color = Quiet, fontSize = 14.sp)
                }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    leadingIcon = { Mark(Glyph.SEARCH, Quiet, 19) },
                    placeholder = { Text(t("搜索品牌、机型或型号代码", "Brand, phone or model code"), fontSize = 14.sp) },
                    trailingIcon = if (query.isNotEmpty()) {
                        { Action(t("清空搜索", "Clear search"), Glyph.CROSS) { query = "" } }
                    } else null,
                    shape = RoundedCornerShape(18.dp))
                LazyRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filters.size) { index ->
                        FilterChip(selected = filter == index, onClick = { filter = index },
                            label = { Text(filters[index]) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent,
                                selectedLabelColor = White), shape = RoundedCornerShape(16.dp))
                    }
                }
                if (results.isEmpty()) {
                    Text(t("没有匹配项", "No matches"), Modifier.padding(12.dp), color = Quiet)
                    TextButton({ query = ""; filter = 0 }) { Text(t("重置筛选", "Reset filters")) }
                }
                key(query, filter) {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(results, key = { it.name }) { mode ->
                            val selected = current == mode
                            Surface(onClick = { choose(mode); open = false }, color = White,
                                shape = RoundedCornerShape(16.dp),
                                border = if (selected) BorderStroke(1.dp, Accent) else null) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 57.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(mode.title(t), color = if (selected) Accent else Ink,
                                            fontWeight = FontWeight.Medium, fontSize = 15.sp)
                                        mode.brand?.let { brand ->
                                            Text(brand.title + "  ·  " + mode.modelCode, color = Quiet,
                                                fontSize = 13.sp, lineHeight = 18.sp)
                                        }
                                    }
                                    if (selected) Mark(Glyph.CHECK, Accent, 19)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
