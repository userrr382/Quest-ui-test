package com.example.questui.ui

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.atan
import kotlin.math.min
import kotlin.math.tan

/**
 * Параметры шлема Cardboard (cardboard_device.proto из Cardboard SDK).
 * vAlign: 0 = лоток снизу, 1 = по центру, 2 = лоток сверху.
 */
internal class CbParams(
    val vendor: String,
    val model: String,
    val s2l: Float,
    val ipd: Float,
    val fovDeg: FloatArray,
    val vAlign: Int,
    val tray: Float,
    val k: FloatArray,
) {
    val name: String get() = if (model.isNotBlank()) model else "Cardboard"

    /** r_distorted = r * (1 + k1 r² + k2 r⁴ + ...) */
    fun factor(r2: Float): Float {
        var rf = 1f
        var f = 1f
        for (ki in k) { rf *= r2; f += ki * rf }
        return f
    }
}

/** Cardboard v1: значения из SDK (qrcode/cardboard_v1). */
internal val cbV1 = CbParams(
    "Google, Inc.", "Cardboard v1",
    s2l = 0.042f, ipd = 0.06f,
    fovDeg = floatArrayOf(40f, 40f, 40f, 40f),
    vAlign = 0, tray = 0.035f,
    k = floatArrayOf(0.441f, 0.156f)
)

private const val BORDER_M = 0.003f

/** Разбор protobuf DeviceParams. null, если данные неполные. */
internal fun parseCbParams(b: ByteArray): CbParams? {
    var vendor = ""
    var model = ""
    var s2l = 0f
    var ipd = 0f
    var tray = 0f
    var vAlign = 0
    val fov = ArrayList<Float>()
    val ks = ArrayList<Float>()
    var i = 0
    fun varint(): Long {
        var r = 0L
        var sh = 0
        while (i < b.size) {
            val x = b[i++].toInt()
            r = r or ((x and 0x7f).toLong() shl sh)
            if (x and 0x80 == 0) return r
            sh += 7
        }
        throw IllegalStateException("varint")
    }
    fun f32(at: Int): Float =
        ByteBuffer.wrap(b, at, 4).order(ByteOrder.LITTLE_ENDIAN).float
    try {
        while (i < b.size) {
            val tag = varint().toInt()
            val field = tag ushr 3
            when (tag and 7) {
                0 -> { val v = varint(); if (field == 11) vAlign = v.toInt() }
                1 -> i += 8
                5 -> {
                    val v = f32(i); i += 4
                    when (field) { 3 -> s2l = v; 4 -> ipd = v; 6 -> tray = v; 5 -> fov.add(v); 7 -> ks.add(v) }
                }
                2 -> {
                    val len = varint().toInt()
                    when (field) {
                        1 -> vendor = String(b, i, len, Charsets.UTF_8)
                        2 -> model = String(b, i, len, Charsets.UTF_8)
                        5, 7 -> {
                            var j = i
                            while (j + 4 <= i + len) {
                                (if (field == 5) fov else ks).add(f32(j))
                                j += 4
                            }
                        }
                    }
                    i += len
                }
                else -> return null
            }
        }
    } catch (e: Exception) {
        return null
    }
    if (s2l <= 0f || ipd <= 0f) return null
    return CbParams(
        vendor, model, s2l, ipd,
        if (fov.size >= 4) floatArrayOf(fov[0], fov[1], fov[2], fov[3]) else cbV1.fovDeg,
        vAlign,
        if (tray > 0f) tray else cbV1.tray,
        if (ks.isNotEmpty()) ks.toFloatArray() else cbV1.k
    )
}

// ── хранение ──

private const val PREFS = "questui"
private const val KEY = "cb_params"

internal fun loadCbParams(ctx: Context): CbParams {
    val s = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return cbV1
    return try { parseCbParams(Base64.decode(s, Base64.NO_WRAP)) ?: cbV1 } catch (e: Exception) { cbV1 }
}

internal fun saveCbParams(ctx: Context, raw: ByteArray?) {
    val e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
    if (raw == null) e.remove(KEY) else e.putString(KEY, Base64.encodeToString(raw, Base64.NO_WRAP))
    e.apply()
}

// ── QR-код шлема ──

/**
 * Превращает текст QR-кода в параметры шлема, как CardboardParamsUtils в SDK:
 * https://g.co/cardboard это Cardboard v1, https://google.com/cardboard/cfg?p=... содержит
 * параметры (base64url), короткие ссылки раскрываются по редиректам (до 5).
 * Возвращает пару (исходные байты или null для v1, параметры) либо null. Вызывать не из главного потока.
 */
internal fun cbParamsFromQr(text: String): Pair<ByteArray?, CbParams>? {
    var uri = Uri.parse(text.trim()) ?: return null
    if (uri.scheme == null) uri = Uri.parse("https://$uri")
    else if (uri.scheme == "http") uri = Uri.parse(uri.toString().replaceFirst("http://", "https://"))
    var hops = 0
    while (hops <= 5) {
        if (uri.scheme == "https" && uri.authority == "g.co" && uri.path.orEmpty().trim('/') == "cardboard") {
            return null to cbV1
        }
        if (uri.scheme == "https" && uri.authority == "google.com" && uri.path == "/cardboard/cfg") {
            val p = uri.getQueryParameter("p") ?: return null
            val raw = try { Base64.decode(p, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING) } catch (e: Exception) { return null }
            val params = parseCbParams(raw) ?: return null
            return raw to params
        }
        if (uri.scheme == "https" && uri.authority == "google.com" && uri.path.orEmpty().trim('/') == "cardboard") {
            return null to cbV1
        }
        // Короткая ссылка: идём по редиректу
        val next = try {
            val c = URL(uri.toString()).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 5000
            c.readTimeout = 5000
            val loc = c.getHeaderField("Location")
            c.disconnect()
            loc
        } catch (e: Exception) { null } ?: return null
        uri = Uri.parse(next)
        if (uri.scheme == "http") uri = Uri.parse(uri.toString().replaceFirst("http://", "https://"))
        hops++
    }
    return null
}

/** Ищет QR-код в кадрах камеры. */
internal class QrAnalyzer(private val onText: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes[0]
            val buf = plane.buffer
            val rs = plane.rowStride
            val w = image.width
            val h = image.height
            val data = ByteArray(w * h)
            for (row in 0 until h) {
                val pos = row * rs
                if (pos + w > buf.limit()) break
                buf.position(pos)
                buf.get(data, row * w, w)
            }
            val src = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
            val res = reader.decodeWithState(BinaryBitmap(HybridBinarizer(src)))
            onText(res.text)
        } catch (e: Exception) {
            // QR не найден в этом кадре
        } finally {
            reader.reset()
            image.close()
        }
    }
}

// ── геометрия, как в LensDistortion SDK ──

internal class CbGeom(
    val lensLx: Float, val lensRx: Float, val lensY: Float, val ppm: Float,
    val tOuter: Float, val tInner: Float, val tBottom: Float, val tTop: Float,
) {
    val texW get() = tOuter + tInner
    val texH get() = tBottom + tTop
}

/** w, h: весь экран в пикселях, xdpi: пикселей на дюйм. */
internal fun cbGeom(p: CbParams, xdpi: Float, w: Float, h: Float): CbGeom {
    val ppm = xdpi / 0.0254f
    val wm = w / ppm
    val hm = h / ppm
    val yOff = when (p.vAlign) {
        1 -> hm / 2f
        2 -> hm - p.tray - BORDER_M
        else -> p.tray - BORDER_M
    }
    fun ang(distMeters: Float, deg: Float): Float {
        val r = distMeters / p.s2l
        val d = r * p.factor(r * r)
        return min(atan(d), deg * Math.PI.toFloat() / 180f)
    }
    val outer = ang((wm - p.ipd) / 2f, p.fovDeg[0])
    val inner = ang(p.ipd / 2f, p.fovDeg[1])
    val bottom = ang(yOff, p.fovDeg[2])
    val top = ang(hm - yOff, p.fovDeg[3])
    return CbGeom(
        w / 2f - p.ipd / 2f * ppm, w / 2f + p.ipd / 2f * ppm, h - yOff * ppm, ppm,
        tan(outer), tan(inner), tan(bottom), tan(top)
    )
}

/** Пикселей на единицу тангенса угла в виде одного глаза (hw x h). Нужно и интерфейсу для поворота головы. */
internal fun cardboardFocal(p: CbParams, xdpi: Float, hw: Float, h: Float): Float {
    val g = cbGeom(p, xdpi, hw * 2f, h)
    return min(hw / g.texW, h / g.texH)
}
