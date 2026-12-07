package com.primarysuite.app.games.stateswitch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.primarysuite.app.R

/** Grandstander Black, the web slides' title font (`@fontsource/grandstander` 900, OFL). */
val GrandstanderFontFamily = FontFamily(Font(R.font.grandstander_black, FontWeight.Black))

/** The illustrations' line-art black. */
private val INK = Color(0xFF0B0B12)

// The web's T10 "Bouncy Hop" title (SwitchSlide.tsx hopLayers), sizes in em.
private const val OUTLINE = 0.2f // black outline
private const val DROP_X = 0.03f // black drop under the outline
private const val DROP_Y = 0.08f
private const val HALO = 0.14f // halo in the illustration's colour
private const val KEYLINE = 0.025f // thin black edge on the white face
private const val TILT = 6f // degrees, alternating per letter
private const val HOP_UP = 0.03f // odd letters sit higher
private const val HOP_DOWN = 0.025f // even letters lower
private const val DROP_STEPS = 8

/**
 * The slide's word drawn like the web's title: Grandstander Black, letters
 * tilted and hopping alternately, back to front a black outline with a drop,
 * a halo in [accent], and a white face edged with a thin black keyline. All
 * outlines are drawn before any face, so a thick outline never covers the
 * next letter. As large as fits the width and the height it is allowed;
 * it takes only the height it needs.
 */
@Composable
fun SlideTitle(word: String, accent: Color, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.semantics { contentDescription = word }) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        // Measure at 100 px, then scale so the word plus its outline fits the box.
        val fontPx = remember(word, boxW, boxH) {
            val probe = measurer.measure(word, style(100f, density.fontScale, density.density))
            val pad = 2 * (OUTLINE + DROP_X) * 100f
            val byWidth = boxW / (probe.size.width + pad) * 100f
            val byHeight = boxH / (probe.size.height + (OUTLINE * 2 + DROP_Y) * 100f) * 100f
            minOf(byWidth, byHeight).coerceAtLeast(1f)
        }
        val textStyle = style(fontPx, density.fontScale, density.density)
        val full = remember(word, fontPx) { measurer.measure(word, textStyle, constraints = Constraints()) }
        val letters = remember(word, fontPx) {
            word.indices.map { i ->
                Letter(
                    layout = measurer.measure(word[i].toString(), textStyle, constraints = Constraints()),
                    x = full.getHorizontalPosition(i, usePrimaryDirection = true),
                    odd = i % 2 == 1,
                )
            }
        }
        // Only as tall as the word and its outline, so it sits close under the image.
        val heightPx = full.size.height + (OUTLINE * 2 + DROP_Y) * fontPx
        Canvas(Modifier.fillMaxWidth().height(with(density) { heightPx.toDp() })) {
            val origin = Offset((size.width - full.size.width) / 2f, (size.height - full.size.height) / 2f)
            val em = fontPx
            fun layer(color: Color, style: DrawStyle, dx: Float = 0f, dy: Float = 0f) =
                letters.forEach { it.draw(this, origin + Offset(dx, dy), em, color, style) }
            fun stroke(r: Float) = Stroke(width = 2 * r * em, join = StrokeJoin.Round)

            // Black outline, and the glyph slid down-right under it (the web's extrude).
            layer(INK, stroke(OUTLINE))
            for (step in 1..DROP_STEPS) {
                val k = step / DROP_STEPS.toFloat()
                layer(INK, Fill, DROP_X * k * em, DROP_Y * k * em)
            }
            layer(accent, stroke(HALO))
            layer(accent, Fill)
            layer(INK, stroke(KEYLINE))
            layer(Color.White, Fill)
        }
    }
}

private fun style(fontPx: Float, fontScale: Float, density: Float) = TextStyle(
    fontFamily = GrandstanderFontFamily,
    fontWeight = FontWeight.Black,
    // fontPx is pixels; sp converts through density and font scale.
    fontSize = (fontPx / density / fontScale).sp,
)

private class Letter(val layout: TextLayoutResult, val x: Float, val odd: Boolean) {
    fun draw(scope: DrawScope, origin: Offset, em: Float, color: Color, style: DrawStyle) = with(scope) {
        val w = layout.size.width.toFloat()
        val h = layout.size.height.toFloat()
        val topLeft = origin + Offset(x, if (odd) -HOP_UP * em else HOP_DOWN * em)
        translate(topLeft.x, topLeft.y) {
            rotate(if (odd) TILT else -TILT, pivot = Offset(w / 2, h / 2)) {
                drawText(layout, color = color, drawStyle = style)
            }
        }
    }
}
