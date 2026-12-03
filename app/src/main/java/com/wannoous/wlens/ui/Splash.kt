package com.wannoous.wlens.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.wannoous.wlens.R
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow

/**
 * Launch animation: the wordmark holds still, the lens (the "e") grows until its glass sphere
 * fills the screen, then the splash cross-fades into the app. The app content is composed
 * underneath from the first frame, so the animation never delays start-up.
 * Geometry is in wordmark pixels (865x252 bitmap, drawn centered at native size, which is exactly
 * how the window background draws it), and everything scales about the sphere centre.
 */
private const val WM_W = 865f
private const val WM_H = 252f
private const val SPH_X = 429f
private const val SPH_Y = 146.7f
private const val SPH_R = 42f

private const val HOLD1_MS = 170
private const val ZOOM_MS = 1100
private const val HOLD2_MS = 200
private const val FADE_MS = 250

@Composable
fun SplashOverlay(onDone: () -> Unit) {
    val zoom = remember { Animatable(0f) }     // 0..1 over the zoom phase
    val fade = remember { Animatable(1f) }     // overlay alpha
    LaunchedEffect(Unit) {
        // start the clock after the first frame is on screen, so a slow start-up cannot eat the animation
        androidx.compose.runtime.withFrameNanos { }
        kotlinx.coroutines.delay(HOLD1_MS.toLong())
        // always real-time: the system animation scale (off / reduced by the phone's settings or power saving) must not skip it
        kotlinx.coroutines.withContext(object : androidx.compose.ui.MotionDurationScale { override val scaleFactor: Float get() = 1f }) {
            zoom.animateTo(1f, tween(ZOOM_MS, easing = LinearEasing))
            kotlinx.coroutines.delay(HOLD2_MS.toLong())
            fade.animateTo(0f, tween(FADE_MS, easing = LinearEasing))
        }
        onDone()
    }
    Box(Modifier.fillMaxSize().alpha(fade.value).background(Color.Black)) {
        Image(
            painter = painterResource(R.drawable.wlens_splash_letters),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.None,
            alignment = Alignment.Center
        )
        Canvas(Modifier.fillMaxSize()) { drawLens(zoom.value) }
    }
}


private fun DrawScope.drawLens(p: Float) {
    val w = size.width
    val h = size.height
    val left = (w - WM_W) / 2f
    val top = (h - WM_H) / 2f
    val halfDiag = hypot(w, h) / 2f
    val sEnd = 1.08f * halfDiag / SPH_R
    // accelerating zoom, exponential so each frame grows by the same ratio-ish
    val s = exp(ln(sEnd) * p.toDouble().pow(1.4)).toFloat()
    fun px(x: Float) = left + SPH_X + (x - SPH_X) * s
    fun py(y: Float) = top + SPH_Y + (y - SPH_Y) * s
    fun o(x: Float, y: Float) = Offset(px(x), py(y))

    val white = Color.White
    val blue = Color(0xFF0B45B0)

    // ring: white disc, with the bite around the handle cut out in black
    drawCircle(white, radius = 72.5f * s, center = o(428.5f, 146.7f))
    drawLine(Color.Black, o(486f, 197f), o(520f, 231f), strokeWidth = 48f * s, cap = StrokeCap.Round)

    // sphere: dark navy glass, morphing to bright blue glass while zooming
    val m = ((p - 0.55f) / 0.35f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    val sc = o(SPH_X, SPH_Y)
    val sr = SPH_R * s
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF344C81), Color(0xFF0A1A44), Color(0xFF02112B)),
            center = o(415f, 127f), radius = sr * 1.15f
        ),
        radius = sr, center = sc
    )
    if (m > 0f) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF7FA4FF), Color(0xFF2F6BFF), Color(0xFF0B45B0)),
                center = Offset(w * 0.5f, h * 0.45f), radius = maxOf(w, h) * 0.85f
            ),
            radius = sr, center = sc, alpha = m
        )
    }

    // sparkle
    val star = Path().apply {
        moveTo(px(426f), py(103.2f)); lineTo(px(429.5f), py(112.2f)); lineTo(px(440f), py(115.75f))
        lineTo(px(429.5f), py(119.3f)); lineTo(px(426f), py(128.3f)); lineTo(px(422.5f), py(119.3f))
        lineTo(px(412f), py(115.75f)); lineTo(px(422.5f), py(112.2f)); close()
    }
    drawPath(star, white, alpha = 1f - m)

    // blue bar and handle
    drawLine(blue, o(369.5f, 146.5f), o(486.5f, 146.5f), strokeWidth = 27f * s, cap = StrokeCap.Round, alpha = 1f - m)
    drawLine(blue, o(486f, 197f), o(520f, 231f), strokeWidth = 28f * s, cap = StrokeCap.Round, alpha = 1f - m)
}
