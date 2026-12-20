package com.example.questui.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

fun wrapPi(a: Float): Float {
    val twoPi = (2 * PI).toFloat()
    var x = a
    while (x > PI) x -= twoPi
    while (x < -PI) x += twoPi
    return x
}

/** Радиус сферы, на которой висят окна, в метрах. */
private const val SPHERE_R = 1.6f

private val RAD2DEG = (180.0 / PI).toFloat()

/** Матрицы 3x3 хранятся построчно. Столбцы: 0 = право, 1 = верх, 2 = «назад к вам». */
private fun identity() = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

private fun mul(a: FloatArray, b: FloatArray): FloatArray {
    val r = FloatArray(9)
    for (i in 0..2) for (j in 0..2) {
        var s = 0f
        for (k in 0..2) s += a[i * 3 + k] * b[k * 3 + j]
        r[i * 3 + j] = s
    }
    return r
}

/** Возвращает матрице ортонормальность, чтобы ошибки не копились. */
private fun orthonormalize(m: FloatArray) {
    var rx = m[0]; var ry = m[3]; var rz = m[6]
    val rl = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-6f)
    rx /= rl; ry /= rl; rz /= rl
    var ux = m[1]; var uy = m[4]; var uz = m[7]
    val dot = ux * rx + uy * ry + uz * rz
    ux -= dot * rx; uy -= dot * ry; uz -= dot * rz
    val ul = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-6f)
    ux /= ul; uy /= ul; uz /= ul
    // назад = право x верх
    val bx = ry * uz - rz * uy
    val by = rz * ux - rx * uz
    val bz = rx * uy - ry * ux
    m[0] = rx; m[3] = ry; m[6] = rz
    m[1] = ux; m[4] = uy; m[7] = uz
    m[2] = bx; m[5] = by; m[8] = bz
}

/** Оси датчика привязаны к естественной ориентации устройства. Переводим в оси экрана (право, верх). */
private fun toScreen(rot: Int, x: Float, y: Float, out: FloatArray) {
    when (rot) {
        Surface.ROTATION_90 -> { out[0] = -y; out[1] = x }
        Surface.ROTATION_180 -> { out[0] = -x; out[1] = -y }
        Surface.ROTATION_270 -> { out[0] = y; out[1] = -x }
        else -> { out[0] = x; out[1] = y }
    }
}

/**
 * Виртуальная камера в центре сцены, смотрит как «окно в пространство».
 * Полная ориентация (рыскание, тангаж и крен), поэтому горизонт наклоняется вместе с планшетом.
 *
 * Мировая система: x вправо, y вверх, z к вам. Взгляд по умолчанию направлен в -z.
 * Всё считается относительно положения, в котором устройство держали в момент центрирования.
 */
@Stable
class Camera {
    /** Счётчик обновлений. Его чтение внутри graphicsLayer / draw перерисовывает слой без рекомпозиции. */
    var rev by mutableIntStateOf(0); private set
    var source by mutableStateOf("нет")
    var gyroEnabled by mutableStateOf(true)
    var hasSensor by mutableStateOf(false)

    /** Итоговая ориентация камеры в мире. */
    private val o = identity()
    /** Ориентация от датчика (сглаженная). */
    private val s = identity()
    /** Ориентация от интегрирования гироскопа (запасной режим). */
    private val g = identity()

    private val cur = FloatArray(9)
    private var haveCur = false
    private var base: FloatArray? = null
    private var baseRot = Surface.ROTATION_0
    private var lastRot = Surface.ROTATION_0
    private var dragYaw = 0f
    private var dragPitch = 0f
    private val tmp = FloatArray(2)

    // 6DoF (ARCore): положение головы в метрах относительно точки центрирования
    var arActive by mutableStateOf(false); private set
    private var arBase: FloatArray? = null
    private var arP0 = FloatArray(3)
    private val posLocal = FloatArray(3)
    private val pos = FloatArray(3)

    /** Режим с матрицей поворота (GAME_ROTATION_VECTOR или ROTATION_VECTOR). */
    internal fun onMatrix(r: FloatArray, rot: Int) {
        System.arraycopy(r, 0, cur, 0, 9)
        haveCur = true
        lastRot = rot
        val b = base ?: cur.copyOf().also { base = it; baseRot = rot }
        if (!gyroEnabled || arActive) return

        // M = B^T * cur: оси устройства сейчас, записанные в осях устройства при центрировании
        val m = FloatArray(9)
        for (i in 0..2) for (j in 0..2) {
            var sum = 0f
            for (k in 0..2) sum += b[k * 3 + i] * cur[k * 3 + j]
            m[i * 3 + j] = sum
        }

        // Оси экрана (право, верх, назад) в осях устройства: столбцы M со знаком
        val cr: Int; val sr: Float; val cu: Int; val su: Float
        when (rot) {
            Surface.ROTATION_90 -> { cr = 1; sr = -1f; cu = 0; su = 1f }
            Surface.ROTATION_180 -> { cr = 0; sr = -1f; cu = 1; su = -1f }
            Surface.ROTATION_270 -> { cr = 1; sr = 1f; cu = 0; su = -1f }
            else -> { cr = 0; sr = 1f; cu = 1; su = 1f }
        }
        val t = FloatArray(9)
        for (row in 0..2) {
            t[row * 3 + 0] = m[row * 3 + cr] * sr
            t[row * 3 + 1] = m[row * 3 + cu] * su
            t[row * 3 + 2] = m[row * 3 + 2]
        }
        // Переводим строки (x, y устройства) в оси экрана на момент центрирования
        val fixed = FloatArray(9)
        for (col in 0..2) {
            toScreen(baseRot, t[0 * 3 + col], t[1 * 3 + col], tmp)
            fixed[0 * 3 + col] = tmp[0]
            fixed[1 * 3 + col] = tmp[1]
            fixed[2 * 3 + col] = t[2 * 3 + col]
        }

        // Лёгкое сглаживание, чтобы убрать дрожь
        val a = 0.55f
        for (i in 0..8) s[i] += (fixed[i] - s[i]) * a
        orthonormalize(s)
        publish()
    }

    /** Запасной режим: интегрируем угловую скорость гироскопа (рад/с). */
    internal fun onGyro(wx: Float, wy: Float, wz: Float, dt: Float, rot: Int) {
        lastRot = rot
        if (!gyroEnabled || arActive || dt <= 0f || dt > 0.2f) return
        toScreen(rot, wx, wy, tmp)
        val r = tmp[0] * dt   // вокруг оси «право»
        val u = tmp[1] * dt   // вокруг оси «верх»
        val b = wz * dt       // вокруг оси «назад»
        val d = floatArrayOf(
            1f, -b, u,
            b, 1f, -r,
            -u, r, 1f
        )
        val n = mul(g, d)
        System.arraycopy(n, 0, g, 0, 9)
        orthonormalize(g)
        System.arraycopy(g, 0, s, 0, 9)
        publish()
    }

    /** Считать текущее положение устройства «взглядом прямо». */
    fun recenter() {
        arBase = null
        if (haveCur) { base = cur.copyOf(); baseRot = lastRot }
        System.arraycopy(identity(), 0, s, 0, 9)
        System.arraycopy(identity(), 0, g, 0, 9)
        dragYaw = 0f; dragPitch = 0f
        publish()
    }

    /** Осмотр пальцем (если нет датчика или для эмулятора). Значения в радианах. */
    fun drag(dxRad: Float, dyRad: Float) {
        dragYaw = wrapPi(dragYaw - dxRad)
        dragPitch = (dragPitch + dyRad).coerceIn(-1.3f, 1.3f)
        publish()
    }

    fun toggleGyro() {
        gyroEnabled = !gyroEnabled
        if (gyroEnabled) recenter()
    }

    private fun publish() {
        // O = Yaw(drag) * S * Pitch(drag)
        val cy = cos(-dragYaw); val sy = sin(-dragYaw)
        val yaw = floatArrayOf(cy, 0f, sy, 0f, 1f, 0f, -sy, 0f, cy)
        val cp = cos(dragPitch); val sp = sin(dragPitch)
        val pitch = floatArrayOf(1f, 0f, 0f, 0f, cp, -sp, 0f, sp, cp)
        val res = mul(mul(yaw, s), pitch)
        System.arraycopy(res, 0, o, 0, 9)
        // Сдвиг головы в тех же осях, что и ориентация (с учётом поворота пальцем)
        pos[0] = cy * posLocal[0] + sy * posLocal[2]
        pos[1] = posLocal[1]
        pos[2] = -sy * posLocal[0] + cy * posLocal[2]
        rev++
    }

    /**
     * Данные ARCore: m (3x3 построчно, столбцы = право, верх, назад камеры) и положение p в метрах.
     * Всё считается относительно кадра, который был при центрировании.
     */
    fun onAr(m: FloatArray, p: FloatArray) {
        var b = arBase
        if (b == null) {
            b = m.copyOf()
            arBase = b
            arP0 = p.copyOf()
        }
        val res = FloatArray(9)
        for (i in 0..2) for (j in 0..2) {
            var sum = 0f
            for (k in 0..2) sum += b[k * 3 + i] * m[k * 3 + j]
            res[i * 3 + j] = sum
        }
        val dx = p[0] - arP0[0]; val dy = p[1] - arP0[1]; val dz = p[2] - arP0[2]
        for (i in 0..2) posLocal[i] = b[i] * dx + b[3 + i] * dy + b[6 + i] * dz
        System.arraycopy(res, 0, s, 0, 9)
        orthonormalize(s)
        arActive = true
        publish()
    }

    fun arStop() {
        arActive = false
        arBase = null
        posLocal.fill(0f)
        System.arraycopy(identity(), 0, s, 0, 9)
        publish()
    }

    /**
     * Обратная проекция: точка экрана (px от центра, y вниз) в az/el на сфере.
     * out[0] = az, out[1] = el (радианы).
     */
    fun unproject(xPx: Float, yPx: Float, focalPx: Float, out: FloatArray) {
        val cx = xPx / focalPx
        val cy = -yPx / focalPx
        val cz = -1f
        var wx = o[0] * cx + o[1] * cy + o[2] * cz
        var wy = o[3] * cx + o[4] * cy + o[5] * cz
        var wz = o[6] * cx + o[7] * cy + o[8] * cz
        val l = sqrt(wx * wx + wy * wy + wz * wz).coerceAtLeast(1e-6f)
        wx /= l; wy /= l; wz /= l
        // Луч из головы пересекает сферу радиуса R вокруг точки центрирования
        val b = pos[0] * wx + pos[1] * wy + pos[2] * wz
        val c = pos[0] * pos[0] + pos[1] * pos[1] + pos[2] * pos[2] - SPHERE_R * SPHERE_R
        val t = -b + sqrt((b * b - c).coerceAtLeast(0f))
        val qx = pos[0] + t * wx; val qy = pos[1] + t * wy; val qz = pos[2] + t * wz
        out[0] = atan2(qx, -qz)
        out[1] = asin((qy / SPHERE_R).coerceIn(-1f, 1f))
    }

    /**
     * Проекция панели, закреплённой в точке сферы (az вправо, el вверх, радианы).
     * out: [0] x px от центра, [1] y px от центра (вниз), [2] глубина (1 = прямо по взгляду),
     * [3] наклон по Y в градусах, [4] наклон по X в градусах, [5] крен в градусах.
     * Возвращает false, если точка за спиной.
     */
    fun project(az: Float, el: Float, focalPx: Float, out: FloatArray, far: Boolean = false): Boolean {
        if (rev < 0) return false // чтение состояния, чтобы слой перерисовывался
        val ce = cos(el); val se = sin(el)
        val ca = cos(az); val sa = sin(az)
        // направление на панель в мире
        val wx = sa * ce; val wy = se; val wz = -ca * ce
        // точка на сфере радиуса R минус положение головы (для далёких звёзд голова не смещается)
        val rr = if (far) 1f else SPHERE_R
        val rx = wx * rr - (if (far) 0f else pos[0])
        val ry = wy * rr - (if (far) 0f else pos[1])
        val rz = wz * rr - (if (far) 0f else pos[2])
        // в осях камеры
        val cx = rx * o[0] + ry * o[3] + rz * o[6]
        val cy = rx * o[1] + ry * o[4] + rz * o[7]
        val cz = rx * o[2] + ry * o[5] + rz * o[8]
        val d = -cz
        if (d < 0.15f * rr) return false

        // «право» панели и «верх» панели, их наклон к камере (компонента вдоль «назад»)
        val prBack = ca * o[2] + sa * o[8]
        val puBack = (-sa * se) * o[2] + ce * o[5] + (ca * se) * o[8]

        out[0] = focalPx * cx / d
        out[1] = -focalPx * cy / d
        out[2] = d / rr
        out[3] = asin((-prBack).coerceIn(-1f, 1f)) * RAD2DEG
        out[4] = asin((-puBack).coerceIn(-1f, 1f)) * RAD2DEG
        out[5] = atan2(o[3], o[4]) * RAD2DEG
        return true
    }
}

@Suppress("DEPRECATION")
@Composable
fun rememberCamera(): Camera {
    val context = LocalContext.current
    val cam = remember { Camera() }

    LifecycleResumeEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        // Лучший вариант: фьюжн гироскопа и акселерометра без компаса, он не дрейфует
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        cam.hasSensor = sensor != null
        cam.source = when (sensor?.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR -> "гироскоп"
            Sensor.TYPE_ROTATION_VECTOR -> "гироскоп и компас"
            Sensor.TYPE_GYROSCOPE -> "гироскоп (простой)"
            else -> "не найден, тяните пальцем"
        }

        val r = FloatArray(9)
        var last = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val rot = wm.defaultDisplay.rotation
                if (e.sensor.type == Sensor.TYPE_GYROSCOPE) {
                    if (last != 0L) {
                        cam.onGyro(
                            e.values[0], e.values[1], e.values[2],
                            (e.timestamp - last) / 1_000_000_000f, rot
                        )
                    }
                    last = e.timestamp
                } else {
                    SensorManager.getRotationMatrixFromVector(r, e.values)
                    cam.onMatrix(r, rot)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onPauseOrDispose { sm.unregisterListener(listener) }
    }
    return cam
}
