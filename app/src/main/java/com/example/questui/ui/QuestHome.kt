package com.example.questui.ui

import android.Manifest
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.Explore
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.app.ActivityOptions
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import java.util.concurrent.Executors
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
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.PanTool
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
    var passthrough by remember { mutableStateOf(false) }
    var cardboardOn by remember { mutableStateOf(false) }
    var cbParams by remember { mutableStateOf(loadCbParams(ctx)) }
    var scanning by remember { mutableStateOf(false) }
    var cbLens by remember { mutableStateOf(false) }
    var cbTrig by remember { mutableStateOf(false) }
    var frontCam by remember { mutableStateOf(false) }
    var ray by remember { mutableStateOf<Offset?>(null) }
    var topZ by remember { mutableFloatStateOf(1f) }
    var dragTarget by remember { mutableStateOf<WinState?>(null) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    val starTmp = remember { FloatArray(6) }
    val aim = remember { FloatArray(2) }
    val tmp6 = remember { FloatArray(6) }
    val basis = remember { FloatArray(10) }
    var handsOn by remember { mutableStateOf(false) }
    val hands = remember { HandState() }
    var arOn by remember { mutableStateOf(false) }
    var arFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    val arRef = remember { arrayOfNulls<ArTracker>(1) }
    var handPtr by remember { mutableStateOf<Offset?>(null) }
    var handPinch by remember { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val appWins = remember { mutableStateListOf<AppWin>() }
    val rig by produceState<ControllerRig?>(null, ctx) { value = withContext(Dispatchers.IO) { loadRig(ctx) } }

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
    val camCtl = remember {
        LifecycleCameraController(ctx).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        }
    }
    val camWin = wins.getValue(Win.CAMERA)
    val camWanted = camGranted && !arOn && (passthrough || handsOn || scanning || (camWin.running && camWin.open))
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
    // ── трекинг рук ──
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val tracker by produceState<HandTracker?>(null, handsOn) {
        if (handsOn && value == null) value = withContext(Dispatchers.IO) { HandTracker(ctx, hands) }
    }
    LaunchedEffect(handsOn, tracker, camGranted, scanning) {
        val t = tracker
        if (scanning && camGranted) {
            // Ищем QR-код шлема, как в Cardboard SDK
            var last = ""
            var lastAt = 0L
            camCtl.setImageAnalysisAnalyzer(analysisExecutor, QrAnalyzer { text ->
                val now = SystemClock.uptimeMillis()
                if (text == last && now - lastAt < 4000) return@QrAnalyzer
                last = text
                lastAt = now
                val r = cbParamsFromQr(text)
                Handler(Looper.getMainLooper()).post {
                    if (r == null) {
                        Toast.makeText(ctx, "Это не QR-код шлема Cardboard", Toast.LENGTH_SHORT).show()
                    } else {
                        saveCbParams(ctx, r.first)
                        cbParams = r.second
                        scanning = false
                        Toast.makeText(ctx, "Шлем: " + r.second.name, Toast.LENGTH_LONG).show()
                    }
                }
            })
        } else if (handsOn && camGranted && t != null) {
            if (t.ok) {
                camCtl.setImageAnalysisAnalyzer(analysisExecutor, t)
            } else {
                Toast.makeText(ctx, "Модель рук не найдена в приложении", Toast.LENGTH_LONG).show()
                handsOn = false
            }
        } else {
            camCtl.clearImageAnalysisAnalyzer()
        }
    }
    // Щипок = касание: отправляем настоящие события касания в окно приложения
    LaunchedEffect(handsOn, frontCam, passthrough, arOn) {
        if (!handsOn) {
            handPtr = null
            handPinch = false
            return@LaunchedEffect
        }
        val act = ctx.findActivity()
        var isDown = false
        var downTime = 0L
        var lastP = Offset.Zero
        var smooth: Offset? = null
        fun send(action: Int, p: Offset) {
            val a = act ?: return
            val now = SystemClock.uptimeMillis()
            if (action == MotionEvent.ACTION_DOWN) downTime = now
            val pp = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER }
            val pc = MotionEvent.PointerCoords().apply { x = p.x; y = p.y; pressure = 1f; size = 1f }
            val ev = MotionEvent.obtain(
                downTime, now, action, 1, arrayOf(pp), arrayOf(pc),
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
            )
            CardboardInput.injecting = true
            try { a.dispatchTouchEvent(ev) } finally { CardboardInput.injecting = false }
            ev.recycle()
        }
        try {
            snapshotFlow { hands.rev }.collect {
                val w = rootSize.width.toFloat()
                val h = rootSize.height.toFloat()
                if (w <= 0f || h <= 0f) return@collect
                if (!hands.present) {
                    if (isDown) { send(MotionEvent.ACTION_UP, lastP); isDown = false }
                    handPtr = null
                    handPinch = false
                    smooth = null
                    return@collect
                }
                val p4 = handPoint(hands, 4, w, h, frontCam && !arOn, passthrough)
                val p8 = handPoint(hands, 8, w, h, frontCam && !arOn, passthrough)
                val mid = Offset((p4.x + p8.x) / 2f, (p4.y + p8.y) / 2f)
                val prev = smooth
                val sm = if (prev == null) mid else Offset(prev.x + (mid.x - prev.x) * 0.55f, prev.y + (mid.y - prev.y) * 0.55f)
                smooth = sm
                val ratio = hands.pinchRatio()
                val pinch = if (isDown) ratio < 0.55f else ratio < 0.33f
                handPtr = sm
                handPinch = pinch
                lastP = sm
                if (pinch && !isDown) { isDown = true; send(MotionEvent.ACTION_DOWN, sm) }
                else if (pinch && isDown) send(MotionEvent.ACTION_MOVE, sm)
                else if (!pinch && isDown) { isDown = false; send(MotionEvent.ACTION_UP, sm) }
            }
        } finally {
            if (isDown) send(MotionEvent.ACTION_UP, lastP)
        }
    }

    // ── 6DoF головы через ARCore ──
    DisposableEffect(arOn, camGranted) {
        var t: ArTracker? = null
        if (arOn && camGranted) {
            val main = Handler(Looper.getMainLooper())
            val act = ctx.findActivity()
            val nt = ArTracker(
                ctx,
                onPose = { m, p -> main.post { cam.onAr(m, p) } },
                onBg = { b -> main.post { arFrame = b.asImageBitmap() } },
                onStatus = { msg ->
                    main.post {
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        arOn = false
                    }
                }
            )
            if (act != null && nt.prepare(act)) {
                nt.start()
                t = nt
            } else {
                arOn = false
            }
        }
        arRef[0] = t
        onDispose {
            t?.stop()
            arRef[0] = null
            cam.arStop()
            arFrame = null
        }
    }
    SideEffect {
        arRef[0]?.let {
            it.wantBg = passthrough
            it.wantHands = handsOn
            it.hand = tracker
        }
    }

    fun takePhoto() {
        if (arOn) {
            Toast.makeText(ctx, "Фото недоступно в режиме 6DoF", Toast.LENGTH_SHORT).show()
            return
        }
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
    fun launchDevice(app: DeviceApp, bounds: Rect?) {
        val intent = ctx.packageManager.getLaunchIntentForPackage(app.pkg)
        if (intent == null) {
            Toast.makeText(ctx, "Не удалось открыть " + app.label, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (bounds != null) {
                // Если устройство умеет окна произвольного размера, приложение встанет в рамку окна
                val opts = ActivityOptions.makeBasic().setLaunchBounds(bounds)
                ctx.startActivity(intent, opts.toBundle())
            } else {
                ctx.startActivity(intent)
            }
        } catch (e: Exception) {
            Toast.makeText(ctx, "Не удалось открыть " + app.label, Toast.LENGTH_SHORT).show()
        }
    }

    // Отслеживание головы: 0 = касание, 1 = 3DoF (гироскоп), 2 = 6DoF (ARCore)
    val trackMode = if (arOn) 2 else if (cam.gyroEnabled) 1 else 0
    fun setTrack(m: Int) {
        when (m) {
            0 -> { arOn = false; if (cam.gyroEnabled) cam.toggleGyro() }
            1 -> { arOn = false; if (cam.gyroEnabled) cam.recenter() else cam.toggleGyro() }
            else -> {
                if (!cam.gyroEnabled) cam.toggleGyro()
                frontCam = false
                arOn = true
                requestCam()
            }
        }
    }
    fun toggleHands() {
        handsOn = !handsOn
        if (handsOn) {
            if (!passthrough) frontCam = true
            requestCam()
        }
    }
    fun togglePassthrough() {
        passthrough = !passthrough
        if (passthrough) requestCam()
    }

    // Cardboard: масштаб вида считается по линзам, кнопка шлема кликает по центру обзора
    val focalK = if (cardboardOn && cbLens && rootSize.width > 0) {
        cardboardFocal(cbParams, physicalDpi(ctx), rootSize.width.toFloat(), rootSize.height.toFloat()) / rootSize.width
    } else 0.62f
    fun startScan() {
        cardboardOn = false
        if (arOn) setTrack(1)
        frontCam = false
        scanning = true
        requestCam()
    }
    DisposableEffect(cardboardOn) {
        CardboardInput.active = cardboardOn
        CardboardInput.onTrigger = { d -> cbTrig = d }
        CardboardInput.onGear = { startScan() }
        CardboardInput.onBack = { cardboardOn = false }
        onDispose {
            CardboardInput.active = false
            CardboardInput.onTrigger = null
            CardboardInput.onGear = null
            CardboardInput.onBack = null
            cbTrig = false
        }
    }
    LaunchedEffect(cardboardOn, cbTrig) {
        if (!cardboardOn || !cbTrig) return@LaunchedEffect
        val act = ctx.findActivity() ?: return@LaunchedEffect
        val c = Offset(rootSize.width / 2f, rootSize.height / 2f)
        val downTime = SystemClock.uptimeMillis()
        fun send(action: Int) {
            val pp = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER }
            val pc = MotionEvent.PointerCoords().apply { x = c.x; y = c.y; pressure = 1f; size = 1f }
            val ev = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), action, 1, arrayOf(pp), arrayOf(pc),
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
            )
            CardboardInput.injecting = true
            try { act.dispatchTouchEvent(ev) } finally { CardboardInput.injecting = false }
            ev.recycle()
        }
        send(MotionEvent.ACTION_DOWN)
        try {
            while (true) {
                androidx.compose.runtime.withFrameNanos { }
                send(MotionEvent.ACTION_MOVE)
            }
        } finally {
            send(MotionEvent.ACTION_UP)
        }
    }

    fun front(s: WinState) {
        topZ += 1f
        s.z = topZ
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .cardboard(cardboardOn, cbParams, cbLens)
            .onSizeChanged { rootSize = it }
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
                                size.width * focalK,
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
                val f = size.width * focalK
                starField.forEach { (az, el, s) ->
                    if (cam.project(az, el, f, starTmp, true)) {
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
        val fPx = constraints.maxWidth * focalK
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
            if (w == Win.SETTINGS) { selectedTab = 3; launch(Win.LIBRARY); return }
            val s = wins.getValue(w)
            if (!s.open) place(s)
            s.running = true
            s.open = true
            front(s)
            if (w == Win.CAMERA) requestCam()
        }

        fun toggle(w: Win) {
            if (w == Win.SETTINGS) {
                val lib = wins.getValue(Win.LIBRARY)
                if (lib.open && selectedTab == 3) lib.open = false else launch(w)
                return
            }
            val s = wins.getValue(w)
            if (s.open) s.open = false else launch(w)
        }

        fun openDevice(app: DeviceApp) {
            val aw = appWins.firstOrNull { it.app.pkg == app.pkg } ?: AppWin(app).also { appWins.add(it) }
            val s = aw.state
            if (!s.open) place(s)
            s.running = true
            s.open = true
            front(s)
            // Экранный прямоугольник окна, чтобы приложение попыталось встать в него
            var bounds: Rect? = null
            if (cam.project(s.az, s.el, fPx, tmp6)) {
                val sc = (1f / tmp6[2]).coerceAtMost(1.9f)
                val ww = with(dens) { (mainW * 0.6f).toPx() } * sc
                val hh = with(dens) { (mainH * 0.8f).toPx() } * sc
                val cx = constraints.maxWidth / 2f + tmp6[0]
                val cy = constraints.maxHeight / 2f + tmp6[1]
                val l = (cx - ww / 2f).coerceAtLeast(0f)
                val t = (cy - hh / 2f).coerceAtLeast(0f)
                val r = (cx + ww / 2f).coerceAtMost(constraints.maxWidth.toFloat())
                val b = (cy + hh / 2f).coerceAtMost(constraints.maxHeight.toFloat())
                if (r - l > 200f && b - t > 200f) bounds = Rect(l.toInt(), t.toInt(), r.toInt(), b.toInt())
            }
            launchDevice(app, bounds)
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
        if (passthrough && arOn) {
            arFrame?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        // Камера CameraX стартует только при подключённом PreviewView. Для трекинга рук без
        // Passthrough ставим такой же, но невидимый.
        if ((passthrough || handsOn) && camGranted && !arOn && !scanning) {
            AndroidView(
                factory = { c ->
                    PreviewView(c).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        this.controller = camCtl
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (passthrough) 1f else 0.01f }
            )
        }

        // Сканирование QR-кода шлема
        if (scanning) {
            Box(Modifier.fillMaxSize().zIndex(40_000f).background(Color.Black)) {
                if (camGranted && !arOn) {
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
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        if (camGranted) "Наведите камеру на QR-код на шлеме Cardboard" else "Нужно разрешение на камеру",
                        color = Color.White, fontSize = 15.sp,
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    Text(
                        "Отмена", color = Color.White, fontSize = 14.sp,
                        modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.2f))
                            .clickable { scanning = false }.padding(horizontal = 22.dp, vertical = 9.dp)
                    )
                }
            }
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
                            { launch(it) }, { openDevice(it) }
                        ) {
                            SettingsPage(
                                track = trackMode,
                                onTrack = { setTrack(it) },
                                handsOn = handsOn,
                                onHands = { toggleHands() },
                                passthrough = passthrough,
                                onPassthrough = { togglePassthrough() },
                                cardboard = cardboardOn,
                                lens = cbLens,
                                onLens = { cbLens = !cbLens },
                                viewerName = cbParams.name,
                                onScan = { startScan() },
                                onResetViewer = {
                                    saveCbParams(ctx, null)
                                    cbParams = cbV1
                                },
                                onCardboard = {
                                    cardboardOn = !cardboardOn
                                    // В шлеме нужен поворот головы
                                    if (cardboardOn && trackMode == 0) setTrack(1)
                                }
                            )
                        }
                        Win.CAMERA -> CameraApp(
                            controller = camCtl,
                            granted = camGranted,
                            passthrough = passthrough,
                            active = s.open && !arOn,
                            busy = arOn,
                            onRequest = { requestCam() },
                            onShot = { takePhoto() },
                            onFlip = { frontCam = !frontCam },
                            onPassthrough = { togglePassthrough() }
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

        // Окна приложений устройства
        appWins.toList().forEach { aw ->
            key(aw.app.pkg) {
                WindowFrame(
                    cam = cam,
                    fPx = fPx,
                    s = aw.state,
                    title = aw.app.label,
                    w = mainW * 0.6f,
                    h = mainH * 0.8f,
                    onFront = { front(aw.state) },
                    onDragStart = { front(aw.state); startDrag(aw.state) },
                    onDragEnd = { dragTarget = null },
                    onMore = { Q.dark = !Q.dark },
                    onMinimize = { aw.state.open = false },
                    onClose = { appWins.remove(aw) },
                ) {
                    AppHostWindow(aw.app) { openDevice(aw.app) }
                }
            }
        }

        // Док (всегда поверх окон) и его «ручка»
        SpacePanel(
            cam, fPx, dock.az, dock.el,
            Modifier.zIndex(10_000f).size(maxOf(mainW, 640.dp), 58.dp)
        ) {
            QuestDock(
                running = wins.filter { it.value.running }.keys,
                onApp = { toggle(it) },
                onProfile = { Q.dark = !Q.dark },
                onStatus = { toggle(Win.SETTINGS) },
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

        // Руки или контроллеры, курсор и луч поверх всего
        Canvas(Modifier.zIndex(30_000f).fillMaxSize()) {
            var origin = Offset(size.width / 2f, size.height + 24.dp.toPx())
            if (handsOn) {
                val rv = hands.rev
                val mir = frontCam && !arOn
                if (rv >= 0 && hands.present && passthrough) {
                    // С камерой на фоне видно настоящие руки: рисуем скелет
                    val bone = Color.White.copy(alpha = 0.85f)
                    handBones.forEach { (a, b) ->
                        drawLine(
                            bone,
                            handPoint(hands, a, size.width, size.height, mir, passthrough),
                            handPoint(hands, b, size.width, size.height, mir, passthrough),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                    for (i in 0 until 21) {
                        drawCircle(Color(0xFF3B82F6), 3.dp.toPx(), handPoint(hands, i, size.width, size.height, mir, passthrough))
                    }
                }
                handPtr?.let { p ->
                    drawCircle(Color.White.copy(alpha = if (handPinch) 0.5f else 0.2f), 16.dp.toPx(), p)
                    drawCircle(Color.White, 4.dp.toPx(), p)
                }
                if (!passthrough) {
                    // Без Passthrough вместо скелета модели контроллеров на руках
                    rig?.let { r ->
                        var tr: TrackedHand? = null
                        if (rv >= 0 && hands.present) {
                            val p0 = handPoint(hands, 0, size.width, size.height, mir, false)
                            val p9 = handPoint(hands, 9, size.width, size.height, mir, false)
                            val dx = p9.x - p0.x
                            val dy = p9.y - p0.y
                            val len = kotlin.math.sqrt(dx * dx + dy * dy)
                            val have3d = hands.palmBasis(basis, mir)
                            tr = TrackedHand(
                                right = if (mir) !hands.right else hands.right,
                                cx = (p0.x + p9.x) / 2f,
                                cy = (p0.y + p9.y) / 2f,
                                size = (len * 3.2f).coerceIn(size.height * 0.15f, size.height * 0.6f),
                                roll = kotlin.math.atan2(-dx, -dy),
                                basis = if (have3d) basis else null
                            )
                        }
                        drawIntoCanvas { cv -> origin = r.draw(cv.nativeCanvas, size.width, size.height, ray, tr) }
                    }
                }
            } else {
                rig?.let { r ->
                    drawIntoCanvas { cv -> origin = r.draw(cv.nativeCanvas, size.width, size.height, ray) }
                }
            }
            if (cardboardOn && cbLens) {
                // Прицел в центре обзора: кнопка шлема кликает сюда
                val ctr = Offset(size.width / 2f, size.height / 2f)
                val rr = (if (cbTrig) 9.dp else 13.dp).toPx()
                drawCircle(Color.White.copy(alpha = 0.9f), rr, ctr, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                drawCircle(Color.White, 2.5.dp.toPx(), ctr)
            }
            ray?.let { p ->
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
