package com.example.questui.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Бочкообразное искажение под линзы Cardboard. В центре небольшое увеличение,
 * на краю середины стороны картинка берётся ровно по границе, углы чернеют.
 */
private const val LENS_AGSL = """
uniform shader content;
uniform float2 size;
half4 main(float2 fc) {
    float2 uv = (fc / size - 0.5) * 2.0;
    float r2 = dot(uv, uv);
    float k = (1.0 + 0.18 * r2 + 0.05 * r2 * r2) / 1.23;
    float2 p = uv * k;
    if (abs(p.x) > 1.0 || abs(p.y) > 1.0) {
        return half4(0.0, 0.0, 0.0, 1.0);
    }
    return content.eval((p * 0.5 + 0.5) * size);
}
"""

/**
 * Режим Cardboard: интерфейс строится на половину ширины и рисуется дважды, для левого и правого глаза.
 * С Android 13 к каждому глазу добавляется искажение под линзы. Касания идут в левую копию.
 */
internal fun Modifier.cardboard(on: Boolean): Modifier = if (!on) this else composed {
    val content = rememberGraphicsLayer()
    val left = rememberGraphicsLayer()
    val right = rememberGraphicsLayer()
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LENS_AGSL) else null }

    this
        .layout { m, c ->
            val hw = c.maxWidth / 2
            val p = m.measure(Constraints.fixed(hw, c.maxHeight))
            layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
        }
        .drawWithContent {
            val w = size.width.toInt()
            val h = size.height.toInt()
            content.record { this@drawWithContent.drawContent() }
            if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                shader.setFloatUniform("size", size.width, size.height)
                val fx = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
                left.renderEffect = fx
                right.renderEffect = fx
            }
            val eye = IntSize(w, h)
            left.record(this, layoutDirection, eye) { drawLayer(content) }
            right.record(this, layoutDirection, eye) { drawLayer(content) }
            left.topLeft = IntOffset(0, 0)
            right.topLeft = IntOffset(w, 0)
            drawRect(Color.Black, size = Size(size.width * 2f, size.height))
            drawLayer(left)
            drawLayer(right)
        }
}
