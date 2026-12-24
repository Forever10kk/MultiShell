package app.multishell.browser

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF181C32)
val Quiet = Color(0xFF687089)
val Paper = Color(0xFFF5F6FA)
val Accent = Color(0xFF5047DF)
val Edge = Color(0xFFE6E8F2)
val Danger = Color(0xFFC33B4C)
val White = Color.White
val ShellColors = lightColorScheme(
    primary = Accent, onPrimary = White, primaryContainer = Color(0xFFE9E7FF),
    surface = White, background = Paper, onBackground = Ink, onSurface = Ink,
    onSurfaceVariant = Quiet, outline = Quiet, outlineVariant = Edge, error = Danger,
    surfaceContainer = White, surfaceContainerHigh = White, surfaceContainerHighest = Paper
)

enum class Glyph(val data: String) {
    PLUS("M5 12H19 M12 5V19"),
    CROSS("M6 6L18 18 M18 6L6 18"),
    LEFT("M19 12H5 M12 5L5 12L12 19"),
    NEXT("M5 12H19 M12 5L19 12L12 19"),
    BACK("M15 5L8 12L15 19"),
    FORWARD("M9 5L16 12L9 19"),
    SEARCH("M18 10.5A7.5 7.5 0 1 1 3 10.5A7.5 7.5 0 1 1 18 10.5M16 16L21 21"),
    MORE("M5 12h0.1 M12 12h0.1 M19 12h0.1"),
    EDIT("M4 16L16 4Q18 2 20 4Q22 6 20 8L8 20L3 21Z M14 6L18 10"),
    TRASH("M3 6H21 M6 6L7 21H17L18 6 M9 6V3H15V6 M10 10V17 M14 10V17"),
    COPY("M9 9H21V21H9Z M15 6V3H3V15H6"),
    CHECK("M4 12L9.5 17.5L20 6.5"),
    SHIELD("M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5Z M8.5 11.8L11 14.3L15.8 9.5"),
    GLOBE("M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12 M2 12H22 M12 2C6 7 6 17 12 22C18 17 18 7 12 2Z"),
    CASE("M3 7H21V20H3Z M8 7V4H16V7 M3 11Q12 16 21 11 M12 12V15"),
    PLANET("M20 12A8 8 0 1 1 4 12A8 8 0 1 1 20 12 M17 7Q27 3 20 10C14 16 -5 23 5 13"),
    CODE("M7 7L2 12L7 17 M17 7L22 12L17 17 M14 4L10 20"),
    HEART("M12 21L4 13C-3 5 7 0 12 7C17 0 27 5 20 13Z"),
    STACK("M2 7L12 2L22 7L12 12Z M2 12L12 17L22 12 M2 17L12 22L22 17"),
    INFO("M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12 M12 11V17 M12 7V7.3"),
    PHONE("M7 2.5H17Q18.5 2.5 18.5 4V20Q18.5 21.5 17 21.5H7Q5.5 21.5 5.5 20V4Q5.5 2.5 7 2.5Z M11 18.5H13"),
    DESKTOP("M2 4H22V17H2Z M12 17V21 M8 21H16"),
    REFRESH("M20 10A8.5 8.5 0 1 0 20 15 M20 4V10H14"),
    STAR("M12 2L15 8.5L22 9.5L17 14.5L18 21.5L12 18L6 21.5L7 14.5L2 9.5L9 8.5Z"),
    HOME("M3 11L12 3L21 11 M5 10V21H10V15H14V21H19V10"),
    LOCK("M5 10H19V21H5Z M8 10V7A4 4 0 1 1 16 7V10 M12 14V17"),
    GRID("M3 3H10V10H3Z M14 3H21V10H14Z M3 14H10V21H3Z M14 14H21V21H14Z")
}

data class Badge(val color: Color, val icon: Glyph, val label: String)
val badges = listOf(
    Badge(Accent, Glyph.GLOBE, "紫色地球"),
    Badge(Color(0xFF008672), Glyph.CASE, "绿色公文包"),
    Badge(Color(0xFFC36512), Glyph.PLANET, "橙色行星"),
    Badge(Color(0xFF2866D7), Glyph.CODE, "蓝色代码"),
    Badge(Color(0xFFC34477), Glyph.HEART, "粉色爱心"),
    Badge(Color(0xFF535F7C), Glyph.STACK, "灰色叠层")
)

@Composable
fun Mark(glyph: Glyph, color: Color = Ink, size: Int = 22, fill: Boolean = false) {
    val path = remember(glyph) { PathParser().parsePathString(glyph.data).toPath() }
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            if (fill) drawPath(path, color)
            drawPath(path, color, style = Stroke(if (glyph == Glyph.MORE) 3.3f else 1.85f,
                cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Action(label: String, glyph: Glyph, color: Color = Ink, enabled: Boolean = true,
           fill: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
        Mark(glyph, if (enabled) color else color.copy(alpha = .28f), fill = fill)
    }
}

@Composable
fun ProfileIcon(index: Int, size: Int = 48) {
    val badge = badges[index]
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * .32f).dp))
        .background(badge.color.copy(alpha = .10f)), contentAlignment = Alignment.Center) {
        Mark(badge.icon, badge.color, size / 2)
    }
}

@Composable
fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(37.dp).background(Brush.linearGradient(listOf(Color(0xFF7366FF), Accent)),
            RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Mark(Glyph.STACK, White, 24)
        }
        Spacer(Modifier.width(10.dp))
        Text("MultiShell", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-.9).sp)
    }
}

@Composable
fun Primary(label: String, icon: Glyph, onClick: () -> Unit) {
    Button(onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(18.dp)) {
        Mark(icon, White, 21)
        Spacer(Modifier.width(7.dp))
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Headline(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun LayerArt(modifier: Modifier) {
    Canvas(modifier) {
        val ratio = size.width / 190f
        scale(ratio, pivot = Offset.Zero) {
            for (x in 0..12) for (y in 0..12) {
                drawCircle(White.copy(alpha = .16f), .75f, Offset(7f + x * 15f, 4f + y * 15f))
            }
            val tile = Path().apply {
                moveTo(23f, 60f)
                quadraticTo(14f, 55f, 23f, 50f)
                lineTo(86f, 17f)
                quadraticTo(96f, 12f, 106f, 17f)
                lineTo(169f, 50f)
                quadraticTo(178f, 55f, 169f, 60f)
                lineTo(106f, 94f)
                quadraticTo(96f, 99f, 86f, 94f)
                close()
            }
            rotate(-8f, Offset(96f, 84f)) {
                for (i in 2 downTo 0) {
                    translate(0f, i * 27f + 7f) {
                        translate(0f, 5f) {
                            drawPath(tile, Brush.horizontalGradient(listOf(Color(0xFF7677FF),
                                Color(0xFFC2DBFF), Color(0xFF818AFF)), 16f, 175f))
                        }
                        drawPath(tile, Brush.linearGradient(listOf(
                            Color(0xFFEAFAFF), Color(0xFF9DDCFF), Color(0xFF8882FF)),
                            Offset(22f, 21f), Offset(136f, 89f)), alpha = 1f - i * .25f)
                        drawPath(tile, White.copy(.82f), style = Stroke(1.4f))
                    }
                }
                translate(96f, 62f) {
                    scale(1.65f, .86f, Offset.Zero) {
                        val logo = PathParser().parsePathString(Glyph.STACK.data).toPath()
                        translate(-12f, -12f) {
                            drawPath(logo, White, style = Stroke(2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            }
            for ((x, y) in listOf(Offset(28f, 32f), Offset(160f, 128f))) {
                translate(x, y) {
                    drawPath(Path().apply {
                        moveTo(0f, -9f)
                        quadraticTo(1f, -1f, 8f, 0f)
                        quadraticTo(1f, 1f, 0f, 9f)
                        quadraticTo(-1f, 1f, -8f, 0f)
                        quadraticTo(-1f, -1f, 0f, -9f)
                    }, White)
                }
            }
        }
    }
}

@Composable
fun MenuAction(text: String, icon: Glyph, tint: Color = Ink, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text, color = tint) }, onClick = onClick,
        leadingIcon = { Mark(icon, tint, 19) })
}
