package com.example.questui.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

// ───────────────────────────── данные ─────────────────────────────

internal data class Chat(val name: String, val msg: String, val color: Color, val unread: Int = 0)
internal data class Friend(val name: String, val status: String, val color: Color, val online: Boolean)

private val chats = listOf(
    Chat("Алекс", "Го играть?", Color(0xFF7A4BF7), 2),
    Chat("Мира", "Скинь ссылку", Color(0xFF1FB89F)),
    Chat("Дэн", "Буду через 5 минут", Color(0xFFFF8A4A), 1),
    Chat("Лея", "Смотрим кино?", Color(0xFF4A5AB8)),
)

private val friends = listOf(
    Friend("Алекс", "В игре · Beat Arena", Color(0xFF7A4BF7), true),
    Friend("Мира", "В сети", Color(0xFF1FB89F), true),
    Friend("Дэн", "В игре · Sky Racer", Color(0xFFFF8A4A), true),
    Friend("Лея", "Была 20 мин назад", Color(0xFF4A5AB8), false),
    Friend("Тим", "Не в сети", Color(0xFFB8664A), false),
)

private val Round22 = RoundedCornerShape(22.dp)
private val Round32 = RoundedCornerShape(32.dp)

private fun nowStr(): String = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))

// ───────────────────────────── док ─────────────────────────────

@Composable
internal fun QuestDock(
    running: Set<Win>,
    onApp: (Win) -> Unit,
    onProfile: () -> Unit,
    onStatus: () -> Unit,
    onAllApps: () -> Unit,
) {
    var time by remember { mutableStateOf(nowStr()) }
    LaunchedEffect(Unit) {
        while (true) {
            time = nowStr()
            delay(10_000)
        }
    }
    Row(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, CircleShape)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // профиль
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFFFFB066), Color(0xFFFF6B4A))))
                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                .clickable(onClick = onProfile),
            contentAlignment = Alignment.Center
        ) {
            Text("Я", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Spacer(Modifier.width(6.dp))

        // время, сеть, батарея. По нажатию открываются быстрые настройки
        Row(
            Modifier
                .clip(CircleShape)
                .clickable(onClick = onStatus)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(time, color = Q.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Icon(Icons.Filled.Wifi, null, tint = Q.TextPrimary, modifier = Modifier.size(16.dp))
            Icon(Icons.Filled.BatteryFull, null, tint = Q.TextPrimary, modifier = Modifier.size(18.dp))
        }

        // колокольчик со счётчиком
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Notifications, null, tint = Q.TextPrimary, modifier = Modifier.size(19.dp))
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-1).dp, y = 1.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Q.Accent),
                contentAlignment = Alignment.Center
            ) {
                Text("4", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Cast, null, tint = Q.TextSecondary, modifier = Modifier.size(18.dp))
        }

        Spacer(Modifier.width(4.dp))
        Box(Modifier.width(1.dp).height(26.dp).background(Q.Divider))

        // приложения
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Win.values().forEach { w ->
                DockIcon(w, w in running) { onApp(w) }
            }
        }

        Box(Modifier.width(1.dp).height(26.dp).background(Q.Divider))
        Spacer(Modifier.width(6.dp))
        // «все приложения»
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Q.Pill)
                .clickable(onClick = onAllApps),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Apps, null, tint = Q.TextPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun DockIcon(app: Win, running: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(app.a, app.b)))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(app.icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        // точка под иконкой запущенного приложения
        Box(
            Modifier
                .padding(top = 3.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(if (running) Q.TextPrimary else Color.Transparent)
        )
    }
}

/** Тонкая белая «ручка» под доком: за неё перетаскивают док. Область касания больше самой полоски. */
@Composable
internal fun Handle() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(110.dp, 5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.85f))
        )
    }
}

// ───────────────────────────── строка окна ─────────────────────────────

@Composable
internal fun WindowBar(
    title: String,
    onMore: () -> Unit,
    onExpand: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, CircleShape)
            .padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            color = Q.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        BarButton(Icons.Filled.MoreHoriz, onMore)
        BarButton(Icons.Filled.OpenInFull, onExpand)
        BarButton(Icons.Filled.Remove, onMinimize)
        BarButton(Icons.Filled.Close, onClose)
    }
}

@Composable
private fun BarButton(icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = Q.TextPrimary, modifier = Modifier.size(16.dp))
    }
}

// ───────────────────────────── библиотека ─────────────────────────────

internal val tabs = listOf("Всё", "Встроенные", "Устройство", "Настройки")
internal val builtInApps = listOf(Win.CAMERA, Win.BROWSER, Win.NOTES, Win.CALC, Win.CHAT, Win.FRIENDS)

private sealed interface LibItem { val key: String }
private class BuiltItem(val win: Win) : LibItem { override val key: String = "b:" + win.name }
private class DevItem(val app: DeviceApp) : LibItem { override val key: String = "d:" + app.pkg }

@Composable
internal fun LibraryWindow(
    selectedTab: Int,
    onTab: (Int) -> Unit,
    devApps: List<DeviceApp>?,
    onBuiltIn: (Win) -> Unit,
    onDevice: (DeviceApp) -> Unit,
    settings: @Composable () -> Unit,
) {
    val libItems = remember(selectedTab, devApps) {
        val b = builtInApps.map { BuiltItem(it) }
        val d = (devApps ?: emptyList()).map { DevItem(it) }
        val all: List<LibItem> = when (selectedTab) {
            1 -> b
            2 -> d
            else -> b + d
        }
        all
    }
    Box(
        Modifier
            .fillMaxSize()
            .clip(Round32)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, Round32)
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 26.dp, end = 22.dp, top = 20.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    tabs.forEachIndexed { i, t ->
                        val sel = i == selectedTab
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(if (sel) Q.PillSelected else Q.Pill)
                                .clickable { onTab(i) }
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        ) {
                            Text(
                                t,
                                color = if (sel) Q.OnSelected else Q.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Q.Pill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Search, null, tint = Q.TextPrimary, modifier = Modifier.size(19.dp))
                }
            }
            if (selectedTab == 3) {
                settings()
                return@Column
            }
            if (selectedTab != 1 && devApps == null) {
                Text("Загрузка приложений…", color = Q.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 26.dp, bottom = 8.dp))
            } else if (selectedTab == 2 && devApps != null && devApps.isEmpty()) {
                Text("Приложения не найдены", color = Q.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 26.dp, bottom = 8.dp))
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(130.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(start = 26.dp, end = 26.dp, bottom = 26.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(libItems, key = { item -> item.key }) { item ->
                    when (item) {
                        is BuiltItem -> AppTile(
                            item.win.title, "Встроенное",
                            Brush.linearGradient(listOf(item.win.a, item.win.b)),
                            { onBuiltIn(item.win) }
                        ) {
                            Icon(item.win.icon, null, tint = Color.White, modifier = Modifier.size(38.dp))
                        }
                        is DevItem -> AppTile(
                            item.app.label, "Приложение",
                            Brush.linearGradient(listOf(Q.Pill, Q.Pill)),
                            { onDevice(item.app) }
                        ) {
                            val bmp = item.app.icon
                            if (bmp != null) Image(bitmap = bmp, contentDescription = null, modifier = Modifier.size(52.dp))
                            else Icon(Icons.Filled.Apps, null, tint = Q.TextPrimary, modifier = Modifier.size(38.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTile(
    name: String,
    sub: String,
    brush: Brush,
    onClick: () -> Unit,
    art: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.55f)
                .clip(Round22)
                .background(brush)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { art() }
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(name, color = Q.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Q.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ───────────────────────────── боковые панели ─────────────────────────────

@Composable
private fun SidePanel(title: String, action: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .clip(Round32)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, Round32)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, color = Q.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Q.Pill),
                contentAlignment = Alignment.Center
            ) {
                Icon(action, null, tint = Q.TextPrimary, modifier = Modifier.size(16.dp))
            }
        }
        content()
    }
}

@Composable
private fun Avatar(name: String, color: Color, online: Boolean? = null) {
    Box(Modifier.size(38.dp)) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(color),
            contentAlignment = Alignment.Center
        ) {
            Text(name.first().toString(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        if (online != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Q.Panel)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(if (online) Color(0xFF34D17B) else Color(0xFF6B7280))
            )
        }
    }
}

@Composable
internal fun ChatPanel() {
    SidePanel("Сообщения", Icons.Filled.Edit) {
        chats.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(c.name, c.color)
                Column(Modifier.weight(1f)) {
                    Text(c.name, color = Q.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(c.msg, color = Q.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (c.unread > 0) {
                    Box(
                        Modifier.size(18.dp).clip(CircleShape).background(Q.Accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${c.unread}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .align(Alignment.End)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF7A4BF7))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("Го в Beat Arena?", color = Color.White, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun FriendsPanel() {
    SidePanel("Друзья", Icons.Filled.PersonAdd) {
        Text("В СЕТИ · 3", color = Q.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        friends.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(f.name, f.color, f.online)
                Column {
                    Text(f.name, color = Q.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(
                        f.status,
                        color = if (f.online) Q.TextSecondary else Q.TextSecondary.copy(alpha = 0.6f),
                        fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// ───────────────────────────── настройки главного меню ─────────────────────────────

/** Режим отслеживания головы: 0 = касание, 1 = 3DoF (гироскоп), 2 = 6DoF (ARCore). */
@Composable
internal fun SettingsPage(
    track: Int,
    onTrack: (Int) -> Unit,
    handsOn: Boolean,
    onHands: () -> Unit,
    passthrough: Boolean,
    onPassthrough: () -> Unit,
    cardboard: Boolean,
    onCardboard: () -> Unit,
    lens: Boolean,
    onLens: () -> Unit,
    viewerName: String,
    onScan: () -> Unit,
    onResetViewer: () -> Unit,
) {
    var wifi by remember { mutableStateOf(true) }
    var bt by remember { mutableStateOf(true) }
    var dnd by remember { mutableStateOf(false) }
    var bright by remember { mutableFloatStateOf(0.7f) }
    var vol by remember { mutableFloatStateOf(0.5f) }
    val hint = when (track) {
        1 -> "3DoF: поворот головы по гироскопу, положение не меняется"
        2 -> "6DoF: поворот и перемещение головы через ARCore"
        else -> "Осмотр пальцем, без датчиков"
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 26.dp, end = 26.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Отслеживание головы", color = Q.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(Q.Pill).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Касание", "3DoF", "6DoF").forEachIndexed { i, t ->
                val sel = i == track
                Box(
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (sel) Q.PillSelected else Color.Transparent)
                        .clickable { onTrack(i) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        t,
                        color = if (sel) Q.OnSelected else Q.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        Text(hint, color = Q.TextSecondary, fontSize = 11.sp)

        Text("Режимы", color = Q.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Icons.Filled.PanTool, "Руки", handsOn, Modifier.weight(1f)) { onHands() }
            Tile(Icons.Filled.Visibility, "Passthrough", passthrough, Modifier.weight(1f)) { onPassthrough() }
            Tile(Icons.Filled.Explore, "Cardboard", cardboard, Modifier.weight(1f)) { onCardboard() }
            Tile(Icons.Filled.WbSunny, "Тёмная тема", Q.dark, Modifier.weight(1f)) { Q.dark = !Q.dark }
        }

        if (cardboard) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(if (lens) Q.PillSelected else Q.Pill)
                    .clickable { onLens() }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (lens) "Коррекция линз: включена" else "Коррекция линз: выключена",
                    color = if (lens) Q.OnSelected else Q.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium
                )
            }
        }
        Text("Шлем Cardboard: $viewerName", color = Q.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Сканировать QR" to onScan, "Cardboard v1" to onResetViewer).forEach { (t, act) ->
                Box(
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(Q.Pill)
                        .clickable { act() }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(t, color = Q.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (cardboard) {
            Text("Касание экрана: клик по прицелу. Шестерёнка внизу: сканировать QR шлема. Стрелка слева сверху: выход", color = Q.TextSecondary, fontSize = 11.sp)
        }

        Text("Быстрые настройки", color = Q.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Icons.Filled.Wifi, "Wi-Fi", wifi, Modifier.weight(1f)) { wifi = !wifi }
            Tile(Icons.Filled.Bluetooth, "Bluetooth", bt, Modifier.weight(1f)) { bt = !bt }
            Tile(Icons.Filled.DoNotDisturbOn, "Не беспокоить", dnd, Modifier.weight(1f)) { dnd = !dnd }
        }
        SliderRow(Icons.Filled.WbSunny, bright) { bright = it }
        SliderRow(Icons.Filled.VolumeUp, vol) { vol = it }
    }
}

@Composable
private fun Tile(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (on) Q.PillSelected else Q.Pill)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, null, tint = if (on) Q.OnSelected else Q.TextPrimary, modifier = Modifier.size(20.dp))
        Text(
            label, color = if (on) Q.OnSelected else Q.TextPrimary, fontSize = 10.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SliderRow(icon: ImageVector, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = Q.TextPrimary, modifier = Modifier.size(18.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = Q.PillSelected,
                activeTrackColor = Q.PillSelected,
                inactiveTrackColor = Q.Pill
            )
        )
    }
}
