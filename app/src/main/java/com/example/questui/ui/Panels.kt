package com.example.questui.ui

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

internal data class DockApp(val icon: ImageVector, val a: Color, val b: Color)
internal data class AppCard(val name: String, val sub: String, val a: Color, val b: Color, val cat: Int)
internal data class Chat(val name: String, val msg: String, val color: Color, val unread: Int = 0)
internal data class Friend(val name: String, val status: String, val color: Color, val online: Boolean)

internal val dockApps = listOf(
    DockApp(Icons.Filled.VideoLibrary, Color(0xFF4F8CFF), Color(0xFF2B5FE0)), // Библиотека
    DockApp(Icons.Filled.ShoppingBag, Color(0xFFFFA24A), Color(0xFFF2711C)),  // Магазин
    DockApp(Icons.Filled.Forum, Color(0xFFA06BFF), Color(0xFF6B3FE0)),        // Сообщения
    DockApp(Icons.Filled.PhotoCamera, Color(0xFFFF5D7A), Color(0xFFE02B57)),  // Камера
    DockApp(Icons.Filled.Language, Color(0xFF2FD6C0), Color(0xFF0E9E94)),     // Браузер
    DockApp(Icons.Filled.Movie, Color(0xFF3A3D46), Color(0xFF16181D)),        // Кино
    DockApp(Icons.Filled.Groups, Color(0xFF59C2FF), Color(0xFF2B86D6)),       // Люди
    DockApp(Icons.Filled.Settings, Color(0xFF8A93A3), Color(0xFF596070)),     // Настройки
)

internal val tabs = listOf("Всё", "Игры", "Приложения", "Социальное")

private val cards = listOf(
    AppCard("Beat Arena", "Игра · Ритм", Color(0xFF5B3DF5), Color(0xFFB44CFF), 1),
    AppCard("Sky Racer", "Игра · Гонки", Color(0xFF0FA3B1), Color(0xFF3AD29F), 1),
    AppCard("Fit Studio", "Фитнес", Color(0xFFFF6B4A), Color(0xFFFFB347), 2),
    AppCard("Cinema", "Видео", Color(0xFF283593), Color(0xFF5C6BC0), 2),
    AppCard("Puzzle Room", "Игра · Головоломка", Color(0xFF2E7D32), Color(0xFF9CCC65), 1),
    AppCard("Galaxy Map", "Образование", Color(0xFF880E4F), Color(0xFFEC407A), 2),
    AppCard("Music Lounge", "Социальное · Музыка", Color(0xFF00695C), Color(0xFF26C6DA), 3),
    AppCard("Paint 3D", "Творчество", Color(0xFFF9A825), Color(0xFFFF7043), 2),
    AppCard("Party Rooms", "Социальное", Color(0xFFC2185B), Color(0xFFFF8A65), 3),
    AppCard("Chess Club", "Игра · Настольная", Color(0xFF37474F), Color(0xFF78909C), 1),
)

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
    running: Set<Int>,
    onApp: (Int) -> Unit,
    onProfile: () -> Unit,
    onStatus: () -> Unit,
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
            dockApps.forEachIndexed { i, a ->
                DockIcon(a, i in running) { onApp(i) }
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
                .clickable { },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Apps, null, tint = Q.TextPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun DockIcon(app: DockApp, running: Boolean, onClick: () -> Unit) {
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

/** Тонкая белая «ручка» под доком: за неё в Quest перетаскивают панель. */
@Composable
internal fun Handle() {
    Box(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.85f))
    )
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

@Composable
internal fun LibraryWindow(
    selectedTab: Int,
    onTab: (Int) -> Unit,
    selectedCard: Int,
    onCard: (Int) -> Unit,
) {
    val visible = remember(selectedTab) {
        if (selectedTab == 0) cards else cards.filter { it.cat == selectedTab }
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
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Q.Pill)
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Недавние", color = Q.TextPrimary, fontSize = 13.sp)
                    Icon(Icons.Filled.ArrowDropDown, null, tint = Q.TextPrimary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Q.Pill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Search, null, tint = Q.TextPrimary, modifier = Modifier.size(19.dp))
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(start = 26.dp, end = 26.dp, bottom = 26.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visible, key = { it.name }) { c ->
                    val idx = cards.indexOf(c)
                    CardTile(c, selected = idx == selectedCard) { onCard(if (idx == selectedCard) -1 else idx) }
                }
            }
        }
        // шеврон на левом краю окна, как в Quest
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = 6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Q.Pill),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.ChevronLeft, null, tint = Q.TextSecondary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun CardTile(c: AppCard, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.graphicsLayer {
            val s = if (selected) 1.03f else 1f
            scaleX = s; scaleY = s
        },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.55f)
                .clip(Round22)
                .background(Brush.linearGradient(listOf(c.a, c.b)))
                .then(if (selected) Modifier.border(2.5.dp, Color.White, Round22) else Modifier)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.BottomStart
        ) {
            Text(
                c.name.first().toString(),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)
            )
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Запустить", color = Color(0xFF111318), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(c.name, color = Q.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(c.sub, color = Q.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

// ───────────────────────────── быстрые настройки ─────────────────────────────

@Composable
internal fun QuickSettings(onClose: () -> Unit) {
    var wifi by remember { mutableStateOf(true) }
    var bt by remember { mutableStateOf(true) }
    var dnd by remember { mutableStateOf(false) }
    var rec by remember { mutableStateOf(false) }
    var bright by remember { mutableFloatStateOf(0.7f) }
    var vol by remember { mutableFloatStateOf(0.5f) }

    Column(
        Modifier
            .fillMaxSize()
            .clip(Round32)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, Round32)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Быстрые настройки", color = Q.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Q.Pill).clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, null, tint = Q.TextPrimary, modifier = Modifier.size(15.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Icons.Filled.Wifi, "Wi-Fi", wifi, Modifier.weight(1f)) { wifi = !wifi }
            Tile(Icons.Filled.Bluetooth, "Bluetooth", bt, Modifier.weight(1f)) { bt = !bt }
            Tile(Icons.Filled.DoNotDisturbOn, "Не беспокоить", dnd, Modifier.weight(1f)) { dnd = !dnd }
            Tile(Icons.Filled.FiberManualRecord, "Запись", rec, Modifier.weight(1f)) { rec = !rec }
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
