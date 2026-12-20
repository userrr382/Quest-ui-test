package com.example.questui.ui

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.random.Random

/**
 * Если панель наклоняется «не в ту сторону» на вашем устройстве, поменяйте знак.
 * Должно быть так: панель слева/справа/сверху/снизу «смотрит» на вас.
 */
private const val TILT_Y = 1f
private const val TILT_X = 1f

// «Пыль» в воздухе вокруг камеры: азимут, высота, яркость
private val starField = run {
    val r = Random(42)
    val pi = PI.toFloat()
    List(140) { Triple(r.nextFloat() * 2 * pi - pi, (r.nextFloat() - 0.5f) * 2.4f, r.nextFloat()) }
}

// «Пыль» в воздухе вокруг камеры: азимут, высота, яркость
private val starField = run {
    val r = Random(42)
    val pi = PI.toFloat()
    List(140) { Triple(r.nextFloat() * 2 * pi - pi, (r.nextFloat() - 0.5f) * 2.4f, r.nextFloat()) }
}

private fun rad(deg: Float) = (deg * PI / 180.0).toFloat()

private fun Modifier.dragHandle(key: Any, onStart: () -> Unit, onEnd: () -> Unit): Modifier =
    pointerInput(key) {
        detectDragGestures(
            onDragStart = { onStart() },
            onDragEnd = { onEnd() },
            onDragCancel = { onEnd() },
            onDrag = { change, _ -> change.consume() }
        )
    }

@Composable
fun QuestHome() {
    val cam = rememberCamera()
    val dens = LocalDensity.current
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var quick by remember { mutableStateOf(false) }
    var passthrough by remember { mutableStateOf(false) }
    var frontCam by remember { mutableStateOf(false) }
    var ray by remember { mutableStateOf<Offset?>(null) }
    var topZ by remember { mutableFloatStateOf(1f) }
    var dragTarget by remember { mutableStateOf<WinState?>(null) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    val starTmp = remember { FloatArray(6) }
    val aim = remember { FloatArray(2) }
    val tmp6 = remember { FloatArray(6) }

    // Сначала открыты только центральное меню (Библиотека) и док
    val wins = remember {
        val m = Win.values().filter { it.framed }.associateWith { WinState() }
        m.getValue(Win.LIBRARY).apply { running = true; open = true }
        m
    }
    val dock = remember { WinState() }

    // ── камера ──
    var camGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        camGranted = res[Manifest.permission.CAMERA] == true
        if (!camGranted) passthrough = false
    }
    fun requestCam() {
        if (camGranted) return
        permLauncher.launch(
            if (Build.VERSION.SDK_INT < 29) arrayOf(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            else arrayOf(Manifest.permission.CAMERA)
        )
    }
    val camCtl = remember { LifecycleCameraController(ctx) }
    val camWin = wins.getValue(Win.CAMERA)
    val camWanted = camGranted && (passthrough || (camWin.running && camWin.open))
    DisposableEffect(camWanted, owner) {
        if (camWanted) {
            try { camCtl.bindToLifecycle(owner) } catch (e: Exception) { }
        }
        onDispose {
            if (camWanted) {
                try { camCtl.unbind() } catch (e: Exception) { }
            }
        }
    }
    LaunchedEffect(frontCam) {
        try {
            camCtl.cameraSelector =
                if (frontCam) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        } catch (e: Exception) { }
    }
    fun takePhoto() {
        if (!camGranted) { requestCam(); return }
        val name = "QuestUI_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/QuestUI")
        }
        val opts = ImageCapture.OutputFileOptions
            .Builder(ctx.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            .build()
        try {
            camCtl.takePicture(
                opts,
                ContextCompat.getMainExecutor(ctx),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        Toast.makeText(ctx, "Фото сохранено в Pictures/QuestUI", Toast.LENGTH_SHORT).show()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Toast.makeText(ctx, "Не удалось сделать фото: " + exception.message, Toast.LENGTH_SHORT).show()
                    }
                }
            )
        } catch (e: Exception) {
            Toast.makeText(ctx, "Камера ещё не готова", Toast.LENGTH_SHORT).show()
        }
    }

    // ── приложения устройства ──
    val devApps by produceState<List<DeviceApp>?>(null, ctx) {
        value = withContext(Dispatchers.IO) { loadDeviceApps(ctx) }
    }
    fun launchDevice(app: DeviceApp) {
        val intent = ctx.packageManager.getLaunchIntentForPackage(app.pkg)
        if (intent == null) {
            Toast.makeText(ctx, "Не удалось открыть " + app.label, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(ctx, "Не удалось открыть " + app.label, Toast.LENGTH_SHORT).show()
        }
    }

    fun front(s: WinState) {
        topZ += 1f
        s.z = topZ
    }

    val qsP by animateFloatAsState(if (quick) 1f else 0f, label = "quickPresence")

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Q.BgTop, Q.BgBottom)))
            // Луч-«указка» от низа экрана к пальцу. Заодно двигает окно, которое тащат
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    ray = down.position
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val pos = ev.changes.firstOrNull { it.pressed }?.position
                        ray = pos
                        val t = dragTarget
                        if (pos != null && t != null) {
                            cam.unproject(
                                pos.x - size.width / 2f - grab.x,
                                pos.y - size.height / 2f - grab.y,
                                size.width * 0.62f,
                                aim
                            )
                            t.az = wrapPi(aim[0])
                            t.el = aim[1].coerceIn(-1.2f, 1.2f)
                        }
                    } while (ev.changes.any { it.pressed })
                    ray = null
                    dragTarget = null
                }
            }
            // Осмотр пальцем (запасной вариант без гироскопа)
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    cam.drag(drag.x / size.width * 1.4f, drag.y / size.height * 0.9f)
                }
            }
            .drawBehind {
                val f = size.width * 0.62f
                starField.forEach { (az, el, s) ->
                    if (cam.project(az, el, f, starTmp)) {
                        val x = size.width / 2 + starTmp[0]
                        val y = size.height / 2 + starTmp[1]
                        if (x > -10f && x < size.width + 10f && y > -10f && y < size.height + 10f) {
                            drawCircle(
                                Color.White.copy(alpha = 0.10f + 0.35f * s),
                                radius = (0.8f + 1.4f * s) * density,
                                center = Offset(x, y)
                            )
                        }
                    }
                }
            }
    ) {
        val fPx = constraints.maxWidth * 0.62f
        fun elOf(offsetUp: Dp): Float = atan(with(dens) { offsetUp.toPx() } / fPx)

        val mainW = maxWidth * 0.54f
        val mainH = maxHeight * 0.5f

        // Начальные места: Библиотека по центру, док под ней
        remember {
            wins.getValue(Win.LIBRARY).el = elOf(maxHeight * 0.05f)
            dock.el = elOf((-(maxHeight * 0.2f)) - 88.dp)
            true
        }

        fun sizeOf(w: Win): Pair<Dp, Dp> = when (w) {
            Win.CAMERA -> (mainW * 0.78f) to (mainH * 0.92f)
            Win.NOTES -> 270.dp to 300.dp
            Win.CALC -> 250.dp to 350.dp
            Win.CHAT, Win.FRIENDS -> 210.dp to (mainH * 1.1f)
            else -> mainW to mainH
        }

        // Появление нового окна: прямо перед взглядом
        fun place(s: WinState) {
            cam.unproject(0f, 0f, fPx, aim)
            s.az = aim[0]
            s.el = (aim[1] + elOf(36.dp)).coerceIn(-1.2f, 1.2f)
        }

        fun launch(w: Win) {
            if (w == Win.SETTINGS) { quick = !quick; return }
            val s = wins.getValue(w)
            if (!s.open) place(s)
            s.running = true
            s.open = true
            front(s)
            if (w == Win.CAMERA) requestCam()
        }

        fun toggle(w: Win) {
            if (w == Win.SETTINGS) { quick = !quick; return }
            val s = wins.getValue(w)
            if (s.open) s.open = false else launch(w)
        }

        fun startDrag(s: WinState) {
            val p = ray ?: return
            if (cam.project(s.az, s.el, fPx, tmp6)) {
                grab = Offset(
                    p.x - constraints.maxWidth / 2f - tmp6[0],
                    p.y - constraints.maxHeight / 2f - tmp6[1]
                )
                dragTarget = s
            }
        }

        // Passthrough: картинка с камеры вместо фона
        if (passthrough && camGranted) {
            AndroidView(
                factory = { c ->
                    PreviewView(c).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        this.controller = camCtl
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Окна
        Win.values().filter { it.framed }.forEach { w ->
            val s = wins.getValue(w)
            if (s.running) key(w) {
                val (ww, hh) = sizeOf(w)
                WindowFrame(
                    cam = cam,
                    fPx = fPx,
                    s = s,
                    title = w.title,
                    w = ww,
                    h = hh,
                    onFront = { front(s) },
                    onDragStart = { front(s); startDrag(s) },
                    onDragEnd = { dragTarget = null },
                    onMore = { Q.dark = !Q.dark },
                    onMinimize = { s.open = false },
                    onClose = { s.open = false; s.running = false; s.big = false },
                ) {
                    when (w) {
                        Win.LIBRARY -> LibraryWindow(
                            selectedTab, { selectedTab = it }, devApps,
                            { launch(it) }, { launchDevice(it) }
                        )
                        Win.CAMERA -> CameraApp(
                            controller = camCtl,
                            granted = camGranted,
                            passthrough = passthrough,
                            active = s.open,
                            onRequest = { requestCam() },
                            onShot = { takePhoto() },
                            onFlip = { frontCam = !frontCam },
                            onPassthrough = {
                                passthrough = !passthrough
                                if (passthrough) requestCam()
                            }
                        )
                        Win.BROWSER -> BrowserApp()
                        Win.NOTES -> NotesApp()
                        Win.CALC -> CalcApp()
                        Win.CHAT -> ChatPanel()
                        Win.FRIENDS -> FriendsPanel()
                        Win.SETTINGS -> Unit
                    }
                }
            }
        }

        // Док (всегда поверх окон) и его «ручка»
        SpacePanel(
            cam, fPx, dock.az, dock.el,
            Modifier.zIndex(10_000f).size(maxOf(mainW, 640.dp), 58.dp)
        ) {
            QuestDock(
                running = wins.filter { it.value.running }.keys + (if (quick) setOf(Win.SETTINGS) else emptySet()),
                onApp = { toggle(it) },
                onProfile = { Q.dark = !Q.dark },
                onStatus = { quick = !quick },
                onAllApps = { selectedTab = 2; launch(Win.LIBRARY) }
            )
        }
        SpacePanel(
            cam, fPx, dock.az, dock.el + elOf(-44.dp),
            Modifier
                .zIndex(10_000f)
                .size(150.dp, 28.dp)
                .dragHandle(dock, { startDrag(dock) }, { dragTarget = null })
        ) { Handle() }

        // Быстрые настройки над доком
        SpacePanel(
            cam, fPx, dock.az, dock.el + elOf(140.dp),
            Modifier.zIndex(10_001f).size(340.dp, 200.dp), { qsP }
        ) {
            QuickSettings(
                onClose = { quick = false },
                passthrough = passthrough,
                onPassthrough = {
                    passthrough = !passthrough
                    if (passthrough) requestCam()
                }
            )
        }

        // Нижняя строка: гироскоп, центрирование, passthrough
        Row(
            Modifier
                .zIndex(20_000f)
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HudChip(
                onClick = { cam.toggleGyro() },
                label = if (cam.gyroEnabled) "Гироскоп: ${cam.source}" else "Гироскоп выключен"
            ) {
                Icon(Icons.Filled.ScreenRotation, null, tint = Q.TextPrimary, modifier = Modifier.size(18.dp))
            }
            HudChip(onClick = { cam.recenter() }, label = "Центрировать") {
                Icon(Icons.Filled.CenterFocusStrong, null, tint = Q.TextPrimary, modifier = Modifier.size(18.dp))
            }
            HudChip(
                onClick = {
                    passthrough = !passthrough
                    if (passthrough) requestCam()
                },
                label = if (passthrough) "Passthrough: вкл" else "Passthrough: выкл"
            ) {
                Icon(Icons.Filled.Visibility, null, tint = Q.TextPrimary, modifier = Modifier.size(18.dp))
            }
        }

        // Курсор и луч поверх всего
        Canvas(Modifier.zIndex(30_000f).fillMaxSize()) {
            ray?.let { p ->
                val origin = Offset(size.width / 2f, size.height + 24.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.55f), origin, p, strokeWidth = 1.5.dp.toPx())
                drawCircle(Color.White.copy(alpha = 0.25f), 14.dp.toPx(), p)
                drawCircle(Color.White, 4.dp.toPx(), p)
            }
        }
    }
}

/** Окно: тело и строка под ним (название, ···, развернуть, свернуть, закрыть). За строку окно тащат. */
@Composable
private fun BoxScope.WindowFrame(
    cam: Camera,
    fPx: Float,
    s: WinState,
    title: String,
    w: Dp,
    h: Dp,
    onFront: () -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onMore: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dens = LocalDensity.current
    val p by animateFloatAsState(if (s.open) 1f else 0f, label = "winPresence")
    val k by animateFloatAsState(if (s.big) 1.22f else 1f, label = "winScale")
    val wDp = w * k
    val hDp = h * k
    val barEl = s.el - atan(with(dens) { (hDp / 2 + 30.dp).toPx() } / fPx)

    SpacePanel(
        cam, fPx, s.az, s.el,
        Modifier
            .zIndex(s.z)
            .size(wDp, hDp)
            .pointerInput(s) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onFront()
                }
            },
        { p }
    ) { content() }

    SpacePanel(
        cam, fPx, s.az, barEl,
        Modifier
            .zIndex(s.z + 0.5f)
            .size(maxOf(wDp * 0.5f, 240.dp), 38.dp)
            .dragHandle(s, onDragStart, onDragEnd),
        { p }
    ) {
        WindowBar(
            title = title,
            onMore = onMore,
            onExpand = { s.big = !s.big },
            onMinimize = onMinimize,
            onClose = onClose
        )
    }
}

@Composable
private fun HudChip(onClick: () -> Unit, label: String, icon: @Composable () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Q.Panel)
            .border(1.dp, Q.PanelStroke, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon()
        Text(label, color = Q.TextPrimary, fontSize = 13.sp)
    }
}

/**
 * Панель, закреплённая в пространстве вокруг камеры (на сфере).
 * az: куда вправо от стартового взгляда, el: насколько вверх (радианы).
 * presence: 0..1, плавное появление и скрытие.
 */
@Composable
private fun BoxScope.SpacePanel(
    cam: Camera,
    focalPx: Float,
    az: Float,
    el: Float,
    modifier: Modifier,
    presence: () -> Float = { 1f },
    content: @Composable () -> Unit
) {
    val out = remember { FloatArray(6) }
    Box(
        modifier
            .align(Alignment.Center)
            .graphicsLayer {
                val p = presence()
                if (p < 0.01f || !cam.project(az, el, focalPx, out)) {
                    alpha = 0f
                    translationX = 100_000f // уводим за экран, чтобы невидимая панель не ловила касания
                    return@graphicsLayer
                }
                val d = out[2] // 1 = прямо по взгляду, меньше = дальше от центра обзора
                alpha = (((d - 0.30f) / 0.28f).coerceIn(0f, 1f)) * p
                translationX = out[0]
                translationY = out[1]
                // На сфере панель кажется крупнее по краям. Компенсируем перспективу
                val s = (1f / d).coerceAtMost(1.9f) * (0.92f + 0.08f * p)
                scaleX = s
                scaleY = s
                rotationY = out[3] * TILT_Y
                rotationX = out[4] * TILT_X
                rotationZ = out[5]
                cameraDistance = 14f * density
            }
    ) { content() }
}
