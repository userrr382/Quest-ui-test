package com.example.questui.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import kotlin.math.max
import kotlin.math.sqrt

/** Последний результат трекинга: 21 точка кисти в долях кадра (0..1), кадр уже повёрнут «вверх головой». */
@Stable
internal class HandState {
    var rev by mutableIntStateOf(0)
    @Volatile var present = false
    @Volatile var right = true
    @Volatile var frameW = 1
    @Volatile var frameH = 1
    val lm = FloatArray(42)
    /** Глубина точек (как у MediaPipe: меньше = ближе к камере, в масштабе ширины кадра). */
    val lz = FloatArray(21)
    private val sm = FloatArray(9)
    private var smOk = false

    /**
     * Поворот кисти в 3D: столбцы матрицы (по строкам, out[0..8]) это оси X (поперёк ладони),
     * Y (вдоль пальцев), Z (на зрителя) в системе экрана «вправо, вверх, к зрителю».
     * out[9] = длина ладони в пикселях кадра. Углы сглаживаются между вызовами.
     */
    fun palmBasis(out: FloatArray, mirror: Boolean): Boolean {
        if (!present) { smOk = false; return false }
        val fw = frameW.toFloat()
        val fh = frameH.toFloat()
        fun px(i: Int) = (if (mirror) 1f - lm[2 * i] else lm[2 * i]) * fw
        fun py(i: Int) = -lm[2 * i + 1] * fh
        fun pz(i: Int) = -lz[i] * fw
        var ux = px(9) - px(0); var uy = py(9) - py(0); var uz = pz(9) - pz(0)
        val len = sqrt(ux * ux + uy * uy + uz * uz)
        if (len < 1f) return false
        ux /= len; uy /= len; uz /= len
        var sx = px(5) - px(17); var sy = py(5) - py(17); var sz = pz(5) - pz(17)
        // Сторона выбирается так, чтобы при поднятых пальцах ось X смотрела вправо
        if (sx * uy - sy * ux < 0f) { sx = -sx; sy = -sy; sz = -sz }
        val d = sx * ux + sy * uy + sz * uz
        sx -= d * ux; sy -= d * uy; sz -= d * uz
        val sl = sqrt(sx * sx + sy * sy + sz * sz)
        if (sl < 1e-3f) return false
        sx /= sl; sy /= sl; sz /= sl
        val zx = sy * uz - sz * uy
        val zy = sz * ux - sx * uz
        val zz = sx * uy - sy * ux
        val nw = floatArrayOf(sx, ux, zx, sy, uy, zy, sz, uz, zz)
        if (!smOk) { nw.copyInto(sm); smOk = true } else for (i in 0 until 9) sm[i] += (nw[i] - sm[i]) * 0.4f
        // Снова делаем оси ортогональными после сглаживания
        var yx = sm[1]; var yy = sm[4]; var yz = sm[7]
        val yl = sqrt(yx * yx + yy * yy + yz * yz).coerceAtLeast(1e-4f)
        yx /= yl; yy /= yl; yz /= yl
        var xx = sm[0]; var xy = sm[3]; var xz = sm[6]
        val dd = xx * yx + xy * yy + xz * yz
        xx -= dd * yx; xy -= dd * yy; xz -= dd * yz
        val xl = sqrt(xx * xx + xy * xy + xz * xz).coerceAtLeast(1e-4f)
        xx /= xl; xy /= xl; xz /= xl
        val cx = xy * yz - xz * yy
        val cy = xz * yx - xx * yz
        val cz = xx * yy - xy * yx
        out[0] = xx; out[1] = yx; out[2] = cx
        out[3] = xy; out[4] = yy; out[5] = cy
        out[6] = xz; out[7] = yz; out[8] = cz
        out[9] = len
        return true
    }

    /** Расстояние между кончиками большого и указательного пальцев, делённое на размер ладони. */
    fun pinchRatio(): Float {
        val fw = frameW.toFloat()
        val fh = frameH.toFloat()
        fun d(a: Int, b: Int): Float {
            val dx = (lm[2 * a] - lm[2 * b]) * fw
            val dy = (lm[2 * a + 1] - lm[2 * b + 1]) * fh
            return sqrt(dx * dx + dy * dy)
        }
        return d(4, 8) / d(0, 9).coerceAtLeast(1f)
    }
}

/** Соединения костей кисти для отрисовки скелета. */
internal val handBones = listOf(
    0 to 1, 1 to 2, 2 to 3, 3 to 4,
    0 to 5, 5 to 6, 6 to 7, 7 to 8,
    5 to 9, 9 to 10, 10 to 11, 11 to 12,
    9 to 13, 13 to 14, 14 to 15, 15 to 16,
    13 to 17, 17 to 18, 18 to 19, 19 to 20,
    0 to 17,
)

/** Точка кисти на экране. mirror: фронтальная камера. crop: картинка камеры показана на фоне (FILL_CENTER). */
internal fun handPoint(hs: HandState, i: Int, w: Float, h: Float, mirror: Boolean, crop: Boolean): Offset {
    var nx = hs.lm[2 * i]
    val ny = hs.lm[2 * i + 1]
    if (mirror) nx = 1f - nx
    if (!crop) return Offset(nx * w, ny * h)
    val fw = hs.frameW.toFloat().coerceAtLeast(1f)
    val fh = hs.frameH.toFloat().coerceAtLeast(1f)
    val sc = max(w / fw, h / fh)
    return Offset(nx * fw * sc - (fw * sc - w) / 2f, ny * fh * sc - (fh * sc - h) / 2f)
}

/** Анализатор кадров камеры на базе MediaPipe Hand Landmarker. Модель лежит в assets/hand_landmarker.task. */
internal class HandTracker(ctx: Context, private val state: HandState) : ImageAnalysis.Analyzer {
    private val landmarker: HandLandmarker? = try {
        val base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
        val opts = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.VIDEO)
            .setNumHands(1)
            .build()
        HandLandmarker.createFromOptions(ctx, opts)
    } catch (e: Throwable) {
        null
    }
    val ok: Boolean get() = landmarker != null

    private val main = Handler(Looper.getMainLooper())
    private var lastTs = 0L

    override fun analyze(image: ImageProxy) {
        try {
            if (landmarker == null) return
            var bmp = image.toBitmap()
            val rot = image.imageInfo.rotationDegrees
            if (rot != 0) {
                val m = Matrix()
                m.postRotate(rot.toFloat())
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            processBitmap(bmp)
        } catch (e: Exception) {
            // пропускаем кадр
        } finally {
            image.close()
        }
    }

    /** Кадр уже «вверх головой». Вызывается и из анализатора CameraX, и из кадров ARCore. */
    @Synchronized
    fun processBitmap(bmp: Bitmap) {
        val lmk = landmarker ?: return
        try {
            var ts = SystemClock.uptimeMillis()
            if (ts <= lastTs) ts = lastTs + 1
            lastTs = ts
            val res = lmk.detectForVideo(BitmapImageBuilder(bmp).build(), ts)
            val hands = res.landmarks()
            if (hands.isEmpty()) {
                state.present = false
            } else {
                val h = hands[0]
                for (i in 0 until 21) {
                    state.lm[2 * i] = h[i].x()
                    state.lm[2 * i + 1] = h[i].y()
                    state.lz[i] = h[i].z()
                }
                // MediaPipe считает, что кадр зеркальный, а мы подаём его как есть: метка инвертирована
                val hd = res.handedness()
                if (hd.isNotEmpty() && hd[0].isNotEmpty()) state.right = hd[0][0].categoryName() == "Left"
                state.frameW = bmp.width
                state.frameH = bmp.height
                state.present = true
            }
            main.post { state.rev++ }
        } catch (e: Exception) {
            // пропускаем кадр
        }
    }

    fun close() {
        try { landmarker?.close() } catch (e: Exception) { }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
