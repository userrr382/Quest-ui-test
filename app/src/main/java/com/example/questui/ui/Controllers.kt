package com.example.questui.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.sin

/** Модель из OBJ: вершины уже сведены (позиция + текстура + нормаль), координаты нормализованы по высоте. */
internal class ObjModel(
    val pos: FloatArray,
    val nrm: FloatArray,
    val uv: FloatArray,
    val idx: ShortArray,
) {
    val n: Int get() = pos.size / 3
    val tris: Int get() = idx.size / 3
}

internal fun loadObj(ctx: Context, asset: String, texW: Float, texH: Float): ObjModel {
    val v = ArrayList<FloatArray>()
    val vt = ArrayList<FloatArray>()
    val vn = ArrayList<FloatArray>()
    val corners = ArrayList<IntArray>() // подряд по три на треугольник: [v, vt, vn]

    ctx.assets.open(asset).bufferedReader().useLines { lines ->
        for (raw in lines) {
            val l = raw.trim()
            if (l.length < 2) continue
            when {
                l.startsWith("v ") -> {
                    val p = l.split(' ').filter { it.isNotEmpty() }
                    v.add(floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat()))
                }
                l.startsWith("vt ") -> {
                    val p = l.split(' ').filter { it.isNotEmpty() }
                    vt.add(floatArrayOf(p[1].toFloat(), p[2].toFloat()))
                }
                l.startsWith("vn ") -> {
                    val p = l.split(' ').filter { it.isNotEmpty() }
                    vn.add(floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat()))
                }
                l.startsWith("f ") -> {
                    val p = l.split(' ').filter { it.isNotEmpty() }.drop(1).map { c ->
                        val q = c.split('/')
                        val vi = q[0].toInt() - 1
                        val ti = q.getOrNull(1)?.takeIf { it.isNotEmpty() }?.toInt()?.minus(1) ?: -1
                        val ni = q.getOrNull(2)?.takeIf { it.isNotEmpty() }?.toInt()?.minus(1) ?: -1
                        intArrayOf(vi, ti, ni)
                    }
                    for (i in 1 until p.size - 1) {
                        corners.add(p[0]); corners.add(p[i]); corners.add(p[i + 1])
                    }
                }
            }
        }
    }

    // Размер и центр
    var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
    for (p in v) {
        if (p[0] < minX) minX = p[0]; if (p[0] > maxX) maxX = p[0]
        if (p[1] < minY) minY = p[1]; if (p[1] > maxY) maxY = p[1]
        if (p[2] < minZ) minZ = p[2]; if (p[2] > maxZ) maxZ = p[2]
    }
    val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2; val cz = (minZ + maxZ) / 2
    val ext = maxOf(maxX - minX, maxY - minY, maxZ - minZ).coerceAtLeast(1e-6f)

    val map = HashMap<Long, Int>()
    val pos = ArrayList<Float>()
    val nrm = ArrayList<Float>()
    val uv = ArrayList<Float>()
    val idx = ArrayList<Short>()
    for (c in corners) {
        val key = (c[0].toLong() shl 40) or ((c[1] + 1).toLong() shl 20) or (c[2] + 1).toLong()
        var id = map[key]
        if (id == null) {
            id = pos.size / 3
            map[key] = id
            val p = v[c[0]]
            pos.add((p[0] - cx) / ext); pos.add((p[1] - cy) / ext); pos.add((p[2] - cz) / ext)
            val n = if (c[2] >= 0 && c[2] < vn.size) vn[c[2]] else floatArrayOf(0f, 0f, 1f)
            nrm.add(n[0]); nrm.add(n[1]); nrm.add(n[2])
            val t = if (c[1] >= 0 && c[1] < vt.size) vt[c[1]] else floatArrayOf(0f, 0f)
            uv.add(t[0] * texW); uv.add((1f - t[1]) * texH)
        }
        idx.add(id.toShort())
    }
    return ObjModel(pos.toFloatArray(), nrm.toFloatArray(), uv.toFloatArray(), idx.toShortArray())
}

/** Рука, найденная трекингом: на ней рисуется модель контроллера. */
internal class TrackedHand(
    val right: Boolean, val cx: Float, val cy: Float, val size: Float, val roll: Float,
    /** Поворот кисти в 3D (9 чисел по строкам), если известен */
    val basis: FloatArray? = null,
)

/** Две модели контроллеров Quest, нарисованные внизу экрана. Правый «целится» в палец, из него идёт луч. */
internal class ControllerRig(
    private val left: ObjModel,
    private val right: ObjModel,
    tex: android.graphics.Bitmap,
) {
    private val paint = Paint().apply {
        shader = BitmapShader(tex, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        isFilterBitmap = true
        isAntiAlias = true
    }
    private val maxN = maxOf(left.n, right.n)
    private val sxy = FloatArray(maxN * 2)
    private val col = IntArray(maxN)
    private val out = ShortArray(maxOf(left.idx.size, right.idx.size))
    private val r = FloatArray(9)

    // Свет слева сверху спереди
    private val lx = -0.35f
    private val ly = 0.55f
    private val lz = 0.76f

    /**
     * Рисует оба контроллера. aim: точка касания (экран), если есть.
     * tracked: если рука найдена, соответствующий контроллер рисуется на ней, второй стоит внизу.
     * Возвращает экранную точку, из которой выходит луч.
     */
    fun draw(c: Canvas, w: Float, h: Float, aim: Offset?, tracked: TrackedHand? = null): Offset {
        val size = h * 0.36f
        val rcx = w * 0.84f
        val rcy = h * 0.86f
        val lcx = w * 0.16f
        val lcy = h * 0.86f

        if (tracked != null) {
            return if (tracked.right) {
                drawModel(c, left, lcx, lcy, size, 0.55f, 0f, -0.2f)
                drawModel(c, right, tracked.cx, tracked.cy, tracked.size, -0.55f, 0f, tracked.roll, tracked.basis)
            } else {
                val o = drawModel(c, left, tracked.cx, tracked.cy, tracked.size, 0.55f, 0f, tracked.roll, tracked.basis)
                drawModel(c, right, rcx, rcy, size, -0.55f, 0f, 0.2f)
                o
            }
        }

        var yaw = -0.55f
        var pitch = 0f
        if (aim != null) {
            yaw += ((aim.x - rcx) / w * 0.9f).coerceIn(-0.6f, 0.6f)
            pitch += ((aim.y - rcy) / h * 0.5f).coerceIn(-0.6f, 0.4f)
        }
        drawModel(c, left, lcx, lcy, size, 0.55f, 0f, -0.2f)
        return drawModel(c, right, rcx, rcy, size, yaw, pitch, 0.2f)
    }

    private fun drawModel(
        c: Canvas, m: ObjModel, cx: Float, cy: Float, size: Float,
        yaw: Float, pitch: Float, roll: Float, basis: FloatArray? = null,
    ): Offset {
        if (basis != null) {
            // R = (поворот кисти) * Ry(yaw): базовый наклон хвата остаётся
            val cyw = cos(yaw); val syw = sin(yaw)
            for (i in 0 until 3) {
                // Модель развёрнута на 180° вокруг оси взгляда: X и Y меняют знак
                val h0 = -basis[i * 3]; val h1 = -basis[i * 3 + 1]; val h2 = basis[i * 3 + 2]
                r[i * 3] = h0 * cyw - h2 * syw
                r[i * 3 + 1] = h1
                r[i * 3 + 2] = h0 * syw + h2 * cyw
            }
        } else {
            rot(pitch, yaw, roll + Math.PI.toFloat())
        }
        val n = m.n
        for (i in 0 until n) {
            val x = m.pos[i * 3]; val y = m.pos[i * 3 + 1]; val z = m.pos[i * 3 + 2]
            sxy[i * 2] = cx + (r[0] * x + r[1] * y + r[2] * z) * size
            sxy[i * 2 + 1] = cy - (r[3] * x + r[4] * y + r[5] * z) * size
            val nx = m.nrm[i * 3]; val ny = m.nrm[i * 3 + 1]; val nz = m.nrm[i * 3 + 2]
            val tx = r[0] * nx + r[1] * ny + r[2] * nz
            val ty = r[3] * nx + r[4] * ny + r[5] * nz
            val tz = r[6] * nx + r[7] * ny + r[8] * nz
            val d = (tx * lx + ty * ly + tz * lz).coerceAtLeast(0f)
            val g = ((0.32f + 0.68f * d) * 255f).toInt().coerceIn(0, 255)
            col[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
        // Грани, обращённые к зрителю
        var cnt = 0
        val idx = m.idx
        var t = 0
        while (t < idx.size) {
            val a = idx[t].toInt(); val b = idx[t + 1].toInt(); val d = idx[t + 2].toInt()
            val cross = (sxy[b * 2] - sxy[a * 2]) * (sxy[d * 2 + 1] - sxy[a * 2 + 1]) -
                (sxy[b * 2 + 1] - sxy[a * 2 + 1]) * (sxy[d * 2] - sxy[a * 2])
            if (cross >= 0f) {
                out[cnt++] = idx[t]; out[cnt++] = idx[t + 1]; out[cnt++] = idx[t + 2]
            }
            t += 3
        }
        c.drawVertices(Canvas.VertexMode.TRIANGLES, n * 2, sxy, 0, m.uv, 0, col, 0, out, 0, cnt, paint)
        // Верх «кольца» контроллера: отсюда выходит луч
        val px = 0.05f; val py = 0.42f; val pz = 0f
        return Offset(
            cx + (r[0] * px + r[1] * py + r[2] * pz) * size,
            cy - (r[3] * px + r[4] * py + r[5] * pz) * size
        )
    }

    /** R = Rz(roll) * Rx(pitch) * Ry(yaw) */
    private fun rot(ax: Float, ay: Float, az: Float) {
        val cx = cos(ax); val sx = sin(ax)
        val cy = cos(ay); val sy = sin(ay)
        val cz = cos(az); val sz = sin(az)
        // Rx * Ry
        val a00 = cy; val a01 = 0f; val a02 = sy
        val a10 = sx * sy; val a11 = cx; val a12 = -sx * cy
        val a20 = -cx * sy; val a21 = sx; val a22 = cx * cy
        // Rz * (Rx * Ry)
        r[0] = cz * a00 - sz * a10; r[1] = cz * a01 - sz * a11; r[2] = cz * a02 - sz * a12
        r[3] = sz * a00 + cz * a10; r[4] = sz * a01 + cz * a11; r[5] = sz * a02 + cz * a12
        r[6] = a20; r[7] = a21; r[8] = a22
    }
}

internal fun loadRig(ctx: Context): ControllerRig? = try {
    val tex = ctx.assets.open("ctrl_tex.png").use { BitmapFactory.decodeStream(it) }
    val w = tex.width.toFloat()
    val h = tex.height.toFloat()
    ControllerRig(
        loadObj(ctx, "ctrl_left.obj", w, h),
        loadObj(ctx, "ctrl_right.obj", w, h),
        tex
    )
} catch (e: Throwable) {
    null
}
