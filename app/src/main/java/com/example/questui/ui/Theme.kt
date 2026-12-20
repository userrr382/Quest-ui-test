package com.example.questui.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Палитра в духе Horizon OS: тёмные матовые панели с тонкой обводкой.
 * Есть светлый вариант (как на Quest 3S из ролика). Переключается кнопкой «···» в панели окна.
 */
object Q {
    var dark by mutableStateOf(true)

    val BgTop get() = if (dark) Color(0xFF16181D) else Color(0xFF39352F)
    val BgBottom get() = if (dark) Color(0xFF07080A) else Color(0xFF1C1A17)

    val Panel get() = if (dark) Color(0xEB1F2127) else Color(0xF2F4F5F7)
    val PanelStroke get() = if (dark) Color(0x2BFFFFFF) else Color(0x22000000)
    val Pill get() = if (dark) Color(0x1FFFFFFF) else Color(0x14000000)
    val PillSelected get() = if (dark) Color(0xFFE9EBEF) else Color(0xFF1B1D22)
    val OnSelected get() = if (dark) Color(0xFF111318) else Color(0xFFF4F5F7)
    val TextPrimary get() = if (dark) Color(0xFFF2F4F7) else Color(0xFF15171B)
    val TextSecondary get() = if (dark) Color(0xFF9EA5B1) else Color(0xFF666C77)
    val Divider get() = if (dark) Color(0x33FFFFFF) else Color(0x26000000)
    val Accent = Color(0xFF3B82F6)
}

@Composable
fun QuestTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Q.BgBottom,
            surface = Q.Panel,
            onSurface = Q.TextPrimary,
            primary = Q.PillSelected
        ),
        content = content
    )
}
