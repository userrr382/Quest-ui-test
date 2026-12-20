package com.example.questui.ui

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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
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

@Composable
fun QuestHome() {
    val cam = rememberCamera()
    val dens = LocalDensity.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCard by remember { mutableIntStateOf(-1) }
    var windowOpen by remember { mutableStateOf(true) }
    var big by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(setOf(1, 2, 4)) }
    var ray by remember { mutableStateOf<Offset?>(null) }
    val starTmp = remember { FloatArray(6) }

    val k by animateFloatAsState(if (big) 1.22f else 1f, label = "windowScale")
    val winP by animateFloatAsState(if (windowOpen) 1f else 0f, label = "windowPresence")
    val qsP by animateFloatAsState(if (quick) 1f else 0f, label = "quickPresence")

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Q.BgTop, Q.BgBottom)))
            // Луч-«указка» от низа экрана к пальцу, как луч руки в Quest
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    ray = down.position
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        ray = ev.changes.firstOrNull { it.pressed }?.position
                    } while (ev.changes.any { it.pressed })
                    ray = null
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
        val winCy = maxHeight * 0.05f
        val winW = mainW * k
        val winH = mainH * k
        val barY = winCy - winH / 2 - 30.dp
        val dockY = barY - 58.dp
        val handleY = dockY - 44.dp
        val qsH = 200.dp
        val qsY = dockY + 40.dp + qsH / 2

        // Главное окно
        SpacePanel(cam, fPx, 0f, elOf(winCy), Modifier.size(winW, winH), { winP }) {
            LibraryWindow(
                selectedTab, { selectedTab = it },
                selectedCard, { selectedCard = it }
            )
        }
        // Панель окна: название, «···», развернуть, свернуть, закрыть
        SpacePanel(cam, fPx, 0f, elOf(barY), Modifier.size(winW * 0.5f, 38.dp), { winP }) {
            WindowBar(
                title = "Библиотека",
                onMore = { Q.dark = !Q.dark },
                onExpand = { big = !big },
                onMinimize = { windowOpen = false },
                onClose = { windowOpen = false; selectedCard = -1 }
            )
        }
        // Док
        SpacePanel(cam, fPx, 0f, elOf(dockY), Modifier.size(maxOf(mainW, 640.dp), 58.dp)) {
            QuestDock(
                running = running + if (windowOpen) setOf(0) else emptySet(),
                onApp = { i ->
                    if (i == 0) windowOpen = !windowOpen
                    else running = if (i in running) running - i else running + i
                },
                onProfile = { Q.dark = !Q.dark },
                onStatus = { quick = !quick }
            )
        }
        // «Ручка» под доком
        SpacePanel(cam, fPx, 0f, elOf(handleY), Modifier.size(110.dp, 5.dp)) { Handle() }

        // Быстрые настройки над доком
        SpacePanel(cam, fPx, 0f, elOf(qsY), Modifier.size(340.dp, qsH), { qsP }) {
            QuickSettings(onClose = { quick = false })
        }

        // Боковые панели, повёрнуты к вам
        SpacePanel(cam, fPx, rad(33f), elOf(winCy), Modifier.size(200.dp, mainH * 1.1f)) { ChatPanel() }
        SpacePanel(cam, fPx, rad(-33f), elOf(winCy), Modifier.size(200.dp, mainH * 1.1f)) { FriendsPanel() }

        // Нижняя строка: гироскоп и центрирование
        Row(
            Modifier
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
        }

        // Курсор и луч поверх всего
        Canvas(Modifier.fillMaxSize()) {
            ray?.let { p ->
                val origin = Offset(size.width / 2f, size.height + 24.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.55f), origin, p, strokeWidth = 1.5.dp.toPx())
                drawCircle(Color.White.copy(alpha = 0.25f), 14.dp.toPx(), p)
                drawCircle(Color.White, 4.dp.toPx(), p)
            }
        }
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
