package com.example.questui.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.Image
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.view.Surface
import android.view.WindowManager
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.NotYetAvailableException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Офф-экранный контекст OpenGL: ARCore нужна текстура камеры, хотя мы её не рисуем. */
private class OffscreenGl {
    private val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY).also { EGL14.eglInitialize(it, null, 0, null, 0) }
    private val cfg: EGLConfig = run {
        val attrs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val cs = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        EGL14.eglChooseConfig(d, attrs, 0, cs, 0, 1, n, 0)
        cs[0]!!
    }
    private val c = EGL14.eglCreateContext(
        d, cfg, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
    )
    private val s = EGL14.eglCreatePbufferSurface(
        d, cfg, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0
    )
    val tex: Int

    init {
        EGL14.eglMakeCurrent(d, s, s, c)
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, t[0])
        tex = t[0]
    }

    fun release() {
        EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(d, s)
        EGL14.eglDestroyContext(d, c)
        EGL14.eglTerminate(d)
    }
}

/**
 * 6DoF головы через ARCore: положение и ориентация устройства в пространстве.
 * ARCore занимает камеру, поэтому картинку для Passthrough и распознавания рук берём из его кадров.
 */
internal class ArTracker(
    private val ctx: Context,
    private val onPose: (FloatArray, FloatArray) -> Unit,
    private val onBg: (Bitmap) -> Unit,
    private val onStatus: (String) -> Unit,
) {
    @Volatile var wantBg = false
    @Volatile var wantHands = false
    @Volatile var hand: HandTracker? = null
    @Volatile private var running = false

    private val handExec = Executors.newSingleThreadExecutor()
    private val handBusy = AtomicBoolean(false)

    /** Вызывать в главном потоке. Проверяет, что ARCore есть, и при необходимости просит его установить. */
    fun prepare(act: Activity): Boolean {
        return try {
            val api = ArCoreApk.getInstance()
            if (!api.checkAvailability(ctx).isSupported) {
                onStatus("Это устройство не поддерживает ARCore")
                false
            } else if (api.requestInstall(act, true) == ArCoreApk.InstallStatus.INSTALLED) {
                true
            } else {
                onStatus("Установите «Сервисы Google Play для AR» и включите 6DoF снова")
                false
            }
        } catch (e: Exception) {
            onStatus("ARCore недоступен: " + (e.message ?: e.javaClass.simpleName))
            false
        }
    }

    fun start() {
        running = true
        Thread({ loop() }, "ar-tracker").start()
    }

    fun stop() {
        running = false
        handExec.shutdown()
    }

    private fun displayRotation(): Int {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        return wm.defaultDisplay.rotation
    }

    private fun loop() {
        var gl: OffscreenGl? = null
        var session: Session? = null
        try {
            gl = OffscreenGl()
            val ses = Session(ctx)
            session = ses
            val config = Config(ses)
            config.setUpdateMode(Config.UpdateMode.BLOCKING)
            config.setPlaneFindingMode(Config.PlaneFindingMode.DISABLED)
            config.setLightEstimationMode(Config.LightEstimationMode.DISABLED)
            ses.configure(config)
            ses.setCameraTextureName(gl.tex)

            val dm = ctx.resources.displayMetrics
            var rot = displayRotation()
            ses.setDisplayGeometry(rot, dm.widthPixels, dm.heightPixels)

            // Камера может ещё закрываться после CameraX: пробуем несколько раз
            var ok = false
            var tries = 0
            while (running && !ok && tries < 15) {
                try {
                    ses.resume()
                    ok = true
                } catch (e: CameraNotAvailableException) {
                    tries++
                    Thread.sleep(300)
                }
            }
            if (!ok) {
                if (running) onStatus("Камера занята другим приложением")
                return
            }

            val sensor = sensorOrientation(ses)
            val mat = FloatArray(16)
            val m9 = FloatArray(9)
            val p3 = FloatArray(3)
            var errors = 0
            while (running) {
                val r = displayRotation()
                if (r != rot) {
                    rot = r
                    ses.setDisplayGeometry(rot, dm.widthPixels, dm.heightPixels)
                }
                val frame = try {
                    ses.update()
                } catch (e: Exception) {
                    if (++errors > 100) { onStatus("ARCore остановился"); break }
                    Thread.sleep(30)
                    continue
                }
                errors = 0
                val cam = frame.camera
                if (cam.trackingState == TrackingState.TRACKING) {
                    cam.displayOrientedPose.toMatrix(mat, 0)
                    // столбцы матрицы = право, верх, назад; переводим в построчный вид
                    m9[0] = mat[0]; m9[1] = mat[4]; m9[2] = mat[8]
                    m9[3] = mat[1]; m9[4] = mat[5]; m9[5] = mat[9]
                    m9[6] = mat[2]; m9[7] = mat[6]; m9[8] = mat[10]
                    p3[0] = mat[12]; p3[1] = mat[13]; p3[2] = mat[14]
                    onPose(m9.copyOf(), p3.copyOf())
                }
                if (wantBg || wantHands) {
                    var img: Image? = null
                    try {
                        img = frame.acquireCameraImage()
                        val bmp = toUpright(yuvToBitmap(img), sensor, rot)
                        if (wantBg) onBg(bmp)
                        val h = hand
                        if (wantHands && h != null && handBusy.compareAndSet(false, true)) {
                            handExec.execute {
                                try { h.processBitmap(bmp) } finally { handBusy.set(false) }
                            }
                        }
                    } catch (e: NotYetAvailableException) {
                        // кадр ещё не готов
                    } catch (e: Exception) {
                        // пропускаем кадр
                    } finally {
                        img?.close()
                    }
                }
            }
        } catch (e: Throwable) {
            if (running) onStatus("ARCore: " + (e.message ?: e.javaClass.simpleName))
        } finally {
            try { session?.pause() } catch (e: Throwable) { }
            try { session?.close() } catch (e: Throwable) { }
            try { gl?.release() } catch (e: Throwable) { }
        }
    }

    private fun sensorOrientation(ses: Session): Int = try {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        cm.getCameraCharacteristics(ses.cameraConfig.cameraId).get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
    } catch (e: Exception) {
        90
    }

    /** Поворачивает кадр сенсора так, чтобы он был «вверх головой» для текущей ориентации экрана. */
    private fun toUpright(src: Bitmap, sensor: Int, rot: Int): Bitmap {
        val disp = when (rot) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        val deg = (sensor - disp + 360) % 360
        if (deg == 0) return src
        val m = Matrix()
        m.postRotate(deg.toFloat())
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun yuvToBitmap(img: Image): Bitmap {
        val w = img.width
        val h = img.height
        val yP = img.planes[0]
        val uP = img.planes[1]
        val vP = img.planes[2]
        val yb = yP.buffer
        val ub = uP.buffer
        val vb = vP.buffer
        val yRs = yP.rowStride
        val uvRs = uP.rowStride
        val uvPs = uP.pixelStride
        val px = IntArray(w * h)
        for (j in 0 until h) {
            for (i in 0 until w) {
                val y = yb.get(j * yRs + i).toInt() and 0xFF
                val uvIdx = (j shr 1) * uvRs + (i shr 1) * uvPs
                val u = (ub.get(uvIdx).toInt() and 0xFF) - 128
                val v = (vb.get(uvIdx).toInt() and 0xFF) - 128
                var r = y + ((1436 * v) shr 10)
                var g = y - ((352 * u + 731 * v) shr 10)
                var b = y + ((1815 * u) shr 10)
                if (r < 0) r = 0 else if (r > 255) r = 255
                if (g < 0) g = 0 else if (g > 255) g = 255
                if (b < 0) b = 0 else if (b > 255) b = 255
                px[j * w + i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
