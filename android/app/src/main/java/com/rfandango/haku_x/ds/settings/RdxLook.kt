package com.rfandango.haku_x.ds.settings

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rfandango.haku_x.R

/*
 * RetroDS's look for RetroDX's Settings (#89, ds/docs/settings.md), from RetroDS's own drawing
 * (ui.c, key_glass and key_glow): a solid glass panel with a soft light along its top and a thin
 * bright rim; the selected key in RetroDX's green with its light, its rim and a slowly breathing
 * glow; a plain key on the panel a faint lighter glass. Barlow, as RetroDS. The green is the one
 * RetroDS shows RetroDX in (RetroDS #128, the paint's own, deep, no pastel).
 */

val Barlow = FontFamily(
  Font(R.font.ds_barlow_medium, FontWeight.Medium),
  Font(R.font.ds_barlow_bold, FontWeight.Bold),
)

@Immutable
data class RdxColors(
  val light: Boolean,
  val background: Color,
  val panel: Color,
  val text: Color,
  val note: Color,
  val grey: Color,
  val value: Color,
  val selected: Color,
  val ring: Color,
  /** A key lit but not chosen (Advanced's group whose rows are entered): RetroDS's AC_LIT_MID. */
  val lit: Color,
  val line: Color,
)

/** RetroDX's green, the paint's (94, 146, 20): RetroDS's RetroDX accent. */
private val Green = Color(0xFF5E9214)

fun rdxColors(light: Boolean) = if (light) {
  RdxColors(
    light = true,
    background = Color.White,
    panel = Color(0xFFFAFAFD),
    text = Color(0xFF1C1E26),
    note = Color(0xFF6E7280),
    grey = Color(0xFFA0A2AC),
    value = Color(0xFF578712),
    selected = Color(0xFF558512), // (a touch deeper: white on it reads on the light theme)
    ring = Color(0xFF9BE335),
    lit = Color(0xFF68A116),
    line = Color(0x1E282C3C),
  )
} else {
  RdxColors(
    light = false,
    background = Color.Black,
    panel = Color(0xFF16161E),
    text = Color(0xFFF0F0F4),
    note = Color(0xFF9698A6),
    grey = Color(0xFF60626E),
    value = Color(0xFF9BE335),
    selected = Green,
    ring = Color(0xFF9BE335),
    lit = Color(0xFF517E11),
    line = Color(0x16FFFFFF),
  )
}

val LocalRdx = staticCompositionLocalOf { rdxColors(false) }

/** A round box's glow (key_glow): the colour fading outside its edge over [spread]. */
private fun DrawScope.glow(color: Color, radius: Float, spread: Float, alpha: Float, dy: Float = 0f) {
  val steps = 12
  for (i in steps downTo 1) {
    val t = i / steps.toFloat()
    val g = spread * t
    val a = (1 - t).let { it * it * it } * 0.85f * alpha
    drawRoundRect(
      color.copy(alpha = a / steps * 3f),
      topLeft = Offset(-g, -g + dy),
      size = Size(size.width + 2 * g, size.height + 2 * g),
      cornerRadius = CornerRadius(radius + g),
    )
  }
}

/** RetroDS's panel (ui_panel): its shadow, the solid glass, the light along its top, the rim. */
@Composable
fun RdxPanel(modifier: Modifier = Modifier, radius: Dp = 24.dp, content: @Composable BoxScope.() -> Unit) {
  val c = LocalRdx.current
  val shape = RoundedCornerShape(radius)
  Box(
    modifier
      .drawBehind {
        glow(Color.Black, radius.toPx(), 18.dp.toPx(), if (c.light) 0.27f else 0.63f, dy = 6.dp.toPx())
        drawRoundRect(c.panel, cornerRadius = CornerRadius(radius.toPx()))
        val band = minOf(size.height * 0.5f, 60.dp.toPx())
        drawRoundRect(
          Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (c.light) 0.30f else 0.14f), band / size.height to Color.Transparent,
            endY = size.height,
          ),
          cornerRadius = CornerRadius(radius.toPx()),
        )
      }
      .border(
        BorderStroke(
          1.dp,
          if (c.light) {
            Brush.verticalGradient(listOf(Color(0x24282C3C), Color(0x3D282C3C)))
          } else {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.50f), Color.White.copy(alpha = 0.16f)))
          },
        ),
        shape,
      ),
    content = content,
  )
}

/**
 * The selected key's glass and its breathing glow (ui_key, KEY_SEL), or a plain key's (KEY_FLAT);
 * plain false: nothing when not selected (a row).
 */
fun Modifier.rdxKey(c: RdxColors, selected: Boolean, pulse: Float, radius: Dp? = null, plain: Boolean = true): Modifier = drawBehind {
  val r = radius?.toPx() ?: (size.height / 2)
  if (!selected && !plain) {
    // a row not chosen: nothing behind it (RetroDS's rows)
  } else if (selected) {
    glow(c.ring, r, (size.height / 4).coerceIn(8.dp.toPx(), 40.dp.toPx()), pulse)
    drawRoundRect(c.selected.copy(alpha = 0.94f), cornerRadius = CornerRadius(r))
    drawRoundRect(
      Brush.verticalGradient(0f to Color.White.copy(alpha = 0.20f), 0.5f to Color.Transparent, endY = size.height),
      cornerRadius = CornerRadius(r),
    )
  } else if (c.light) {
    drawRoundRect(Color(0xFF282C3C).copy(alpha = 0.07f), cornerRadius = CornerRadius(r))
    drawRoundRect(
      Brush.verticalGradient(0f to Color.White.copy(alpha = 0.35f), 0.45f to Color.Transparent, endY = size.height),
      cornerRadius = CornerRadius(r),
    )
  } else {
    drawRoundRect(Color.White.copy(alpha = 0.07f), cornerRadius = CornerRadius(r))
    drawRoundRect(
      Brush.verticalGradient(0f to Color.White.copy(alpha = 0.10f), 0.55f to Color.Transparent, endY = size.height),
      cornerRadius = CornerRadius(r),
    )
  }
}.then(
  if (selected) {
    Modifier.border(
      BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.20f)))),
      RoundedCornerShape(radius ?: 50.dp),
    )
  } else {
    Modifier
  },
)

/** The selected key's glow, breathing over 2.4 s as RetroDS's (0.55 to 1). */
@Composable
fun rememberPulse(): Float {
  val t = rememberInfiniteTransition(label = "pulse")
  val v by t.animateFloat(
    0.55f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "pulse",
  )
  return v
}

/** A screen's background in the look (OLED black, or white). */
fun Modifier.rdxBackground(c: RdxColors) = background(c.background)
