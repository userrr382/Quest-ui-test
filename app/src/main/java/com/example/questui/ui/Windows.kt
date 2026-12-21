package com.example.questui.ui

import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.graphics.drawable.toBitmap

/** Встроенные приложения. SETTINGS не окно, а быстрые настройки над доком. */
internal enum class Win(
    val title: String,
    val icon: ImageVector,
    val a: Color,
    val b: Color,
    val framed: Boolean = true,
) {
    LIBRARY("Главное меню", Icons.Filled.VideoLibrary, Color(0xFF4F8CFF), Color(0xFF2B5FE0)),
    CAMERA("Камера", Icons.Filled.PhotoCamera, Color(0xFFFF5D7A), Color(0xFFE02B57)),
    BROWSER("Браузер", Icons.Filled.Language, Color(0xFF2FD6C0), Color(0xFF0E9E94)),
    NOTES("Заметки", Icons.Filled.Description, Color(0xFFFFA24A), Color(0xFFF2711C)),
    CALC("Калькулятор", Icons.Filled.Calculate, Color(0xFF3A3D46), Color(0xFF16181D)),
    CHAT("Сообщения", Icons.Filled.Forum, Color(0xFFA06BFF), Color(0xFF6B3FE0)),
    FRIENDS("Друзья", Icons.Filled.Groups, Color(0xFF59C2FF), Color(0xFF2B86D6)),
    SETTINGS("Настройки", Icons.Filled.Settings, Color(0xFF8A93A3), Color(0xFF596070), framed = false),
}

/** Положение и состояние окна в пространстве (az/el в радианах на сфере вокруг камеры). */
@Stable
internal class WinState {
    var running by mutableStateOf(false)
    var open by mutableStateOf(false)
    var big by mutableStateOf(false)
    var az by mutableFloatStateOf(0f)
    var el by mutableFloatStateOf(0f)
    var z by mutableFloatStateOf(0f)
}

/** Окно-«хозяин» запущенного приложения устройства. */
internal class AppWin(val app: DeviceApp, val state: WinState = WinState())

/** Приложение, установленное на устройстве. */
internal class DeviceApp(val label: String, val pkg: String, val icon: ImageBitmap?)

internal fun loadDeviceApps(ctx: Context): List<DeviceApp> = try {
    val pm = ctx.packageManager
    val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(query, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .distinctBy { it.activityInfo.packageName }
        .map { ri ->
            DeviceApp(
                ri.loadLabel(pm).toString(),
                ri.activityInfo.packageName,
                runCatching { ri.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            )
        }
        .sortedBy { it.label.lowercase() }
} catch (e: Exception) {
    emptyList()
}
