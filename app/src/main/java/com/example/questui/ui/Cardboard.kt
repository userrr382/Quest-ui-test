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

/** Расстояние до интерфейса в метрах (как SPHERE_R в Camera): отсюда параллакс глаз. */
private const val UI_DISTANCE = 1.6f

internal fun physicalDpi(ctx: android.content.Context): Float {
    val dm = ctx.resources.displayMetrics
    return if (dm.xdpi > 50f) dm.xdpi else dm.densityDpi.toFloat()
}

/**
 * Как DistortionMesh в Cardboard SDK: точка экрана s (в тангенсах от центра линзы) берёт текстуру глаза
 * в точке Distort(s) = s * (1 + k1 r² + k2 r⁴ ...). Вне поля зрения глаза чёрный цвет.
 */
private const val LENS_AGSL = """
uniform shader content;
uniform float2 res;
uniform float2 lensL;
uniform float2 lensR;
uniform float ppm;
uniform float s2l;
uniform float3 kk;
uniform float4 tf;
uniform float fpx;
uniform float2 cc;
uniform float par;
half4 main(float2 fragCoord) {
    bool isLeft = fragCoord.x < res.x * 0.5;
    float2 lens = isLeft ? lensL : lensR;
    float2 s = (fragCoord - lens) / (ppm * s2l);
    s.y = -s.y;
    float r2 = dot(s, s);
    float f = 1.0 + kk.x * r2 + kk.y * r2 * r2 + kk.z * r2 * r2 * r2;
    float2 t = s * f;
    float tl = isLeft ? tf.x : tf.y;
    float tr = isLeft ? tf.y : tf.x;
    if (t.x < -tl || t.x > tr || t.y < -tf.z || t.y > tf.w) {
        return half4(0.0, 0.0, 0.0, 1.0);
    }
    t.x = t.x - (isLeft ? par : -par);
    float2 p = float2(cc.x + (t.x - (tr - tl) * 0.5) * fpx,
                      cc.y - (t.y - (tf.w - tf.z) * 0.5) * fpx);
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
    /** Обычный режим: касание в любой из двух копий работает как на обычном экране */
    @Volatile var direct = true
    private var dx = 0f
    var onTrigger: ((Boolean) -> Unit)? = null
    var onGear: (() -> Unit)? = null
    var onBack: (() -> Unit)? = null
    private var held = false

    /** true: событие поглощено. */
    fun handle(ev: MotionEvent): Boolean {
        if (!active || injecting) return false
        if (direct) {
            // Правая копия смещена на половину ширины. Сдвиг выбираем при касании и держим до отпускания
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) dx = if (ev.x >= screenW / 2f) screenW / 2f else 0f
            if (dx != 0f) ev.offsetLocation(-dx, 0f)
            return false
        }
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
internal fun Modifier.cardboard(on: Boolean, profile: CbParams, lens: Boolean): Modifier = if (!on) this else composed {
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
            CardboardInput.direct = !lens
            val g = cbGeom(profile, xdpi, w2, h)
            val fpx = min(hw / g.texW, h / g.texH)
            drawRect(Color.Black, size = Size(w2, h))
            if (lens && Build.VERSION.SDK_INT >= 33 && shader != null) {
                shader.setFloatUniform("res", w2, h)
                shader.setFloatUniform("lensL", g.lensLx, g.lensY)
                shader.setFloatUniform("lensR", g.lensRx, g.lensY)
                shader.setFloatUniform("ppm", g.ppm)
                shader.setFloatUniform("s2l", profile.s2l)
                val kk = FloatArray(3)
                for (i in 0 until min(3, profile.k.size)) kk[i] = profile.k[i]
                shader.setFloatUniform("kk", kk)
                shader.setFloatUniform("tf", g.tOuter, g.tInner, g.tBottom, g.tTop)
                shader.setFloatUniform("fpx", fpx)
                shader.setFloatUniform("cc", hw / 2f, h / 2f)
                shader.setFloatUniform("par", profile.ipd / 2f / UI_DISTANCE)
                eyes.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
                eyes.record(this, layoutDirection, IntSize(w2.toInt(), h.toInt())) { drawLayer(content) }
                eyes.topLeft = IntOffset(0, 0)
                drawLayer(eyes)
            } else {
                // Просто два одинаковых экрана рядом
                drawLayer(content)
                translate(left = hw) { drawLayer(content) }
            }
            // Как в Cardboard: разделитель, шестерёнка снизу, стрелка выхода слева сверху
            val dim = Color.White.copy(alpha = 0.55f)
            val dn = density
            drawLine(Color.White.copy(alpha = 0.25f), Offset(hw, 0f), Offset(hw, h), strokeWidth = dn)
            if (!lens) return@drawWithContent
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
