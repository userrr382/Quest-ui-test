package com.example.questui.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private val Round28 = RoundedCornerShape(28.dp)
private val Round22b = RoundedCornerShape(22.dp)

// ───────────────────────────── камера ─────────────────────────────

@Composable
internal fun CameraApp(
    controller: LifecycleCameraController,
    granted: Boolean,
    passthrough: Boolean,
    active: Boolean,
    busy: Boolean = false,
    onRequest: () -> Unit,
    onShot: () -> Unit,
    onFlip: () -> Unit,
    onPassthrough: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .clip(Round28)
            .background(if (passthrough && granted) Color.Transparent else Color.Black)
            .border(1.dp, Q.PanelStroke, Round28)
    ) {
        if (!granted) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Filled.PhotoCamera, null, tint = Color.White, modifier = Modifier.size(34.dp))
                Text("Нужен доступ к камере", color = Color.White, fontSize = 14.sp)
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onRequest)
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                ) {
                    Text("Разрешить", color = Color(0xFF111318), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else if (passthrough) {
            Text(
                "Passthrough включён: изображение с камеры показано на фоне",
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp)
            )
        } else if (busy) {
            Text(
                "Камеру занял режим 6DoF",
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(16.dp)
            )
        } else if (active) {
            AndroidView(
                factory = { c ->
                    PreviewView(c).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        this.controller = controller
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        if (granted) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundBtn(Icons.Filled.FlipCameraAndroid, onFlip)
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .border(3.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onShot)
                )
                RoundBtn(if (passthrough) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, onPassthrough)
            }
        }
    }
}

@Composable
private fun RoundBtn(icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0x66000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

// ───────────────────────────── браузер ─────────────────────────────

private const val START_URL = "https://duckduckgo.com"

private fun normalizeUrl(s: String): String {
    val t = s.trim()
    return when {
        t.isEmpty() -> START_URL
        t.startsWith("http://") || t.startsWith("https://") -> t
        !t.contains(' ') && t.contains('.') -> "https://$t"
        else -> "$START_URL/?q=" + Uri.encode(t)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun BrowserApp() {
    var input by remember { mutableStateOf(START_URL) }
    var web by remember { mutableStateOf<WebView?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .clip(Round28)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, Round28)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallBtn(Icons.Filled.ArrowBack) { web?.let { if (it.canGoBack()) it.goBack() } }
            SmallBtn(Icons.Filled.Refresh) { web?.reload() }
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                textStyle = TextStyle(color = Q.TextPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(Q.TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
                keyboardActions = KeyboardActions(onGo = { web?.loadUrl(normalizeUrl(input)) }),
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(Q.Pill)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            )
            SmallBtn(Icons.Filled.ArrowForward) { web?.loadUrl(normalizeUrl(input)) }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                .clip(Round22b)
        ) {
            AndroidView(
                factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (url != null) input = url
                            }
                        }
                        loadUrl(START_URL)
                        web = this
                    }
                },
                onRelease = { it.destroy() },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun SmallBtn(icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Q.Pill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = Q.TextPrimary, modifier = Modifier.size(18.dp))
    }
}

// ───────────────────────────── заметки ─────────────────────────────

@Composable
internal fun NotesApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("quest_ui", Context.MODE_PRIVATE) }
    var text by remember { mutableStateOf(prefs.getString("notes", "") ?: "") }
    Box(
        Modifier
            .fillMaxSize()
            .clip(Round28)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, Round28)
            .padding(18.dp)
    ) {
        BasicTextField(
            value = text,
            onValueChange = {
                text = it
                prefs.edit().putString("notes", it).apply()
            },
            textStyle = TextStyle(color = Q.TextPrimary, fontSize = 15.sp),
            cursorBrush = SolidColor(Q.TextPrimary),
            modifier = Modifier.fillMaxSize(),
            decorationBox = { inner ->
                Box(Modifier.fillMaxSize()) {
                    if (text.isEmpty()) Text("Начните писать…", color = Q.TextSecondary, fontSize = 15.sp)
                    inner()
                }
            }
        )
    }
}

// ───────────────────────────── калькулятор ─────────────────────────────

private val calcRows = listOf(
    listOf("C", "±", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "-"),
    listOf("1", "2", "3", "+"),
    listOf("0", ".", "="),
)

private fun calcFmt(d: Double): String = when {
    d.isNaN() || d.isInfinite() -> "Ошибка"
    d == d.toLong().toDouble() && kotlin.math.abs(d) < 1e12 -> d.toLong().toString()
    else -> d.toString().take(14)
}

private fun calcOp(a: Double, b: Double, o: Char): Double = when (o) {
    '+' -> a + b
    '-' -> a - b
    '×' -> a * b
    '÷' -> if (b == 0.0) Double.NaN else a / b
    else -> b
}

@Composable
internal fun CalcApp() {
    var disp by remember { mutableStateOf("0") }
    var acc by remember { mutableStateOf<Double?>(null) }
    var op by remember { mutableStateOf<Char?>(null) }
    var fresh by remember { mutableStateOf(true) }

    fun press(k: String) {
        val cur = disp.toDoubleOrNull() ?: 0.0
        when (k) {
            "C" -> { disp = "0"; acc = null; op = null; fresh = true }
            "±" -> {
                if (disp != "0" && disp != "Ошибка") disp = if (disp.startsWith("-")) disp.drop(1) else "-$disp"
            }
            "%" -> { disp = calcFmt(cur / 100); fresh = true }
            "+", "-", "×", "÷" -> {
                val a = acc
                val o = op
                if (a != null && o != null && !fresh) {
                    val r = calcOp(a, cur, o)
                    disp = calcFmt(r)
                    acc = if (r.isNaN()) null else r
                } else {
                    acc = cur
                }
                op = k[0]
                fresh = true
            }
            "=" -> {
                val a = acc
                val o = op
                if (a != null && o != null) {
                    disp = calcFmt(calcOp(a, cur, o))
                    acc = null
                    op = null
                    fresh = true
                }
            }
            else -> {
                if (fresh) {
                    disp = if (k == ".") "0." else k
                    fresh = false
                } else if (k == "." && disp.contains('.')) {
                    // вторая точка не нужна
                } else if (disp.length < 14) {
                    disp = if (disp == "0" && k != ".") k else disp + k
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .clip(Round28)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, Round28)
            .padding(12.dp)
    ) {
        Text(
            disp,
            color = Q.TextPrimary,
            fontSize = 34.sp,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)
        )
        calcRows.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                row.forEach { k -> CalcKey(k, if (k == "0") 2f else 1f) { press(k) } }
            }
        }
    }
}

@Composable
private fun RowScope.CalcKey(label: String, weight: Float, onClick: () -> Unit) {
    val isOp = label in listOf("÷", "×", "-", "+", "=")
    Box(
        Modifier
            .weight(weight)
            .fillMaxSize()
            .padding(3.dp)
            .clip(CircleShape)
            .background(if (isOp) Q.PillSelected else Q.Pill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (isOp) Q.OnSelected else Q.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

// ───────────────────────────── окно приложения устройства ─────────────────────────────

@Composable
internal fun AppHostWindow(app: DeviceApp, onOpen: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .clip(Round28)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, Round28)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        val bmp = app.icon
        if (bmp != null) Image(bitmap = bmp, contentDescription = null, modifier = Modifier.size(64.dp))
        else Icon(Icons.Filled.Apps, null, tint = Q.TextPrimary, modifier = Modifier.size(48.dp))
        Text(app.label, color = Q.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(
            "Приложение запущено. Если на устройстве включены окна произвольного размера, оно откроется в этой рамке, иначе на весь экран.",
            color = Q.TextSecondary,
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
        Box(
            Modifier
                .clip(CircleShape)
                .background(Q.PillSelected)
                .clickable(onClick = onOpen)
                .padding(horizontal = 20.dp, vertical = 9.dp)
        ) {
            Text("Открыть снова", color = Q.OnSelected, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}
