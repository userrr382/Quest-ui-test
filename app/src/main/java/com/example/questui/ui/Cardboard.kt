package com.example.questui.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.MotionEvent
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Профиль смотрового устройства Google Cardboard: расстояние между линзами, от экрана до линзы,
 * от нижнего края (лотка) до центра линзы и коэффициенты искажения линзы.
 */
internal class CbProfile(
    val name: String,
    val ipd: Float,
    val s2l: Float,
    val tray: Float,
    val k1: Float,
    val k2: Float,
)

internal val cbProfiles = listOf(
    CbProfile("Cardboard V2", 0.064f, 0.039f, 0.035f, 0.34f, 0.55f),
    CbProfile("Cardboard V1", 0.060f, 0.042f, 0.035f, 0.441f, 0.156f),
)

/** Положение пользователя глаз относительно сферы интерфейса, метры (как SPHERE_R в Camera). */
private const val UI_DISTANCE = 1.6f

/** Радиус без искажения по радиусу с искажением: r_d = r_u (1 + k1 r_u² + k2 r_u⁴). */
private fun unwarp(rd: Float, p: CbProfile): Float {
    var ru = rd
    repeat(8) {
        val r2 = ru * ru
        val f = ru * (1f + p.k1 * r2 + p.k2 * r2 * r2) - rd
        val df = 1f + 3f * p.k1 * r2 + 5f * p.k2 * r2 * r2
        ru -= f / df
    }
    return ru
}

internal class CbGeom(
    val lensLx: Float, val lensRx: Float, val lensY: Float,
    val ppm: Float, val tx: Float, val ty: Float,
)

/** w, h: полный экран в пикселях. */
internal fun cbGeom(p: CbProfile, xdpi: Float, w: Float, h: Float): CbGeom {
    val ppm = xdpi / 0.0254f
    val half = p.ipd / 2f * ppm
    val lx = w / 2f - half
    val rx = w / 2f + half
    val ly = h - p.tray * ppm
    val dx = max(lx, w / 2f - lx) / ppm / p.s2l
    val dy = max(ly, h - ly) / ppm / p.s2l
    return CbGeom(lx, rx, ly, ppm, unwarp(dx, p), unwarp(dy, p))
}

internal fun physicalDpi(ctx: android.content.Context): Float {
    val dm = ctx.resources.displayMetrics
    return if (dm.xdpi > 50f) dm.xdpi else dm.densityDpi.toFloat()
}

/** Фокусное расстояние в пикселях вида одного глаза (hw: ширина глаза, h: высота), чтобы закрыть поле зрения линзы. */
internal fun cardboardFocal(p: CbProfile, xdpi: Float, hw: Float, h: Float): Float {
    val g = cbGeom(p, xdpi, hw * 2f, h)
    return min(hw / (2f * g.tx), h / (2f * g.ty))
}

private const val LENS_AGSL = """
uniform shader content;
uniform float2 res;
uniform float2 lensL;
uniform float2 lensR;
uniform float ppm;
uniform float s2l;
uniform float2 kk;
uniform float fpx;
uniform float2 cc;
uniform float par;
half4 main(float2 fragCoord) {
    bool isLeft = fragCoord.x < res.x * 0.5;
    float2 lens = isLeft ? lensL : lensR;
    float2 d = (fragCoord - lens) / (ppm * s2l);
    float rd = length(d);
    float ru = rd;
    for (int i = 0; i < 8; i++) {
        float r2 = ru * ru;
        float f = ru * (1.0 + kk.x * r2 + kk.y * r2 * r2) - rd;
        float df = 1.0 + 3.0 * kk.x * r2 + 5.0 * kk.y * r2 * r2;
        ru = ru - f / df;
    }
    float2 t = rd > 0.00001 ? d * (ru / rd) : float2(0.0);
    t.x = t.x - (isLeft ? par : -par);
    float2 p = cc + t * fpx;
    if (p.x < 0.0 || p.y < 0.0 || p.x > cc.x * 2.0 || p.y > cc.y * 2.0) {
        return half4(0.0, 0.0, 0.0, 1.0);
    }
    return content.eval(p);
}
"""

/**
 * Касания в режиме Cardboard. Экран закрыт в шлеме, поэтому любое касание это кнопка-триггер:
 * клик по точке в центре обзора. Шестерёнка снизу по центру меняет профиль, стрелка слева сверху выходит.
 */
internal object CardboardInput {
    @Volatile var active = false
    @Volatile var injecting = false
    var screenW = 0f
    var screenH = 0f
    var density = 1f
    var onTrigger: ((Boolean) -> Unit)? = null
    var onGear: (() -> Unit)? = null
    var onBack: (() -> Unit)? = null
    private var held = false

    /** true: событие поглощено. */
    fun handle(ev: MotionEvent): Boolean {
        if (!active || injecting) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val r = 72f * density
                if (ev.x < r && ev.y < r) onBack?.invoke()
                else if (abs(ev.x - screenW / 2f) < r * 0.7f && ev.y > screenH - r) onGear?.invoke()
                else { held = true; onTrigger?.invoke(true) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (held) { held = false; onTrigger?.invoke(false) }
            }
        }
        return true
    }
}

/**
 * Режим Google Cardboard: интерфейс строится на половину ширины и выводится двумя глазами.
 * Центры линз, их расстояние и искажение берутся из профиля шлема и реальных размеров экрана.
 * С Android 13 искажение считает шейдер, ниже просто делится экран.
 */
internal fun Modifier.cardboard(on: Boolean, profile: CbProfile): Modifier = if (!on) this else composed {
    val ctx = LocalContext.current
    val content = rememberGraphicsLayer()
    val eyes = rememberGraphicsLayer()
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LENS_AGSL) else null }
    val xdpi = physicalDpi(ctx)

    this
        .layout { m, c ->
            val hw = c.maxWidth / 2
            val p = m.measure(Constraints.fixed(hw, c.maxHeight))
            layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
        }
        .drawWithContent {
            val hw = size.width
            val h = size.height
            val w2 = hw * 2f
            content.record { this@drawWithContent.drawContent() }
            CardboardInput.screenW = w2
            CardboardInput.screenH = h
            CardboardInput.density = density
            val g = cbGeom(profile, xdpi, w2, h)
            val fpx = min(hw / (2f * g.tx), h / (2f * g.ty))
            drawRect(Color.Black, size = Size(w2, h))
            if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                shader.setFloatUniform("res", w2, h)
                shader.setFloatUniform("lensL", g.lensLx, g.lensY)
                shader.setFloatUniform("lensR", g.lensRx, g.lensY)
                shader.setFloatUniform("ppm", g.ppm)
                shader.setFloatUniform("s2l", profile.s2l)
                shader.setFloatUniform("kk", profile.k1, profile.k2)
                shader.setFloatUniform("fpx", fpx)
                shader.setFloatUniform("cc", hw / 2f, h / 2f)
                shader.setFloatUniform("par", profile.ipd / 2f / UI_DISTANCE)
                eyes.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
                eyes.record(this, layoutDirection, IntSize(w2.toInt(), h.toInt())) { drawLayer(content) }
                eyes.topLeft = IntOffset(0, 0)
                drawLayer(eyes)
            } else {
                // Без шейдера: два глаза с параллаксом, без искажения
                val par = fpx * profile.ipd / 2f / UI_DISTANCE
                translate(left = par) { drawLayer(content) }
                translate(left = hw - par) { drawLayer(content) }
            }
            // Как в Cardboard: разделитель, шестерёнка снизу, стрелка выхода слева сверху
            val dim = Color.White.copy(alpha = 0.55f)
            val dn = density
            drawLine(Color.White.copy(alpha = 0.25f), Offset(hw, 0f), Offset(hw, h), strokeWidth = dn)
            val gc = Offset(hw, h - 30f * dn)
            drawCircle(dim, 8f * dn, gc, style = Stroke(2f * dn))
            for (i in 0 until 8) {
                val a = (i * PI / 4).toFloat()
                drawLine(
                    dim,
                    Offset(gc.x + cos(a) * 11f * dn, gc.y + sin(a) * 11f * dn),
                    Offset(gc.x + cos(a) * 14f * dn, gc.y + sin(a) * 14f * dn),
                    strokeWidth = 2.5f * dn
                )
            }
            val b = Offset(28f * dn, 28f * dn)
            drawLine(dim, Offset(b.x + 7f * dn, b.y - 10f * dn), Offset(b.x - 3f * dn, b.y), strokeWidth = 2.5f * dn)
            drawLine(dim, Offset(b.x - 3f * dn, b.y), Offset(b.x + 7f * dn, b.y + 10f * dn), strokeWidth = 2.5f * dn)
        }
}
