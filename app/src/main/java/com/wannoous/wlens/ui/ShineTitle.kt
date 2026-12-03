package com.wannoous.wlens.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val SILVER = Brush.horizontalGradient(listOf(Color(0xFFD3D6DD), Color(0xFF9CA0AC), Color(0xFFD3D6DD), Color(0xFFA7ABB6)))

/** Home title in metallic silver with a white shine that sweeps across the whole word about every 6 s while the screen is visible. */
@Composable
fun ShineTitle(title: String, subtitle: String?) {
    val p = remember { Animatable(-0.3f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // runs only while this screen is composed AND the app is on screen (STARTED); stops otherwise
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(450)
            while (true) {
                p.snapTo(-0.3f)
                // real time: the phone's animation scale must not skip it
                withContext(object : androidx.compose.ui.MotionDurationScale { override val scaleFactor: Float get() = 1f }) {
                    p.animateTo(1.3f, tween(1500, easing = FastOutSlowInEasing))
                }
                delay(4500)
            }
        }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Box {
            Text(title, style = TextStyle(brush = SILVER, fontSize = 32.sp, fontWeight = FontWeight.Bold))
            val c = p.value
            val a = (1f - ((kotlin.math.abs(c - 0.5f) - 0.5f) / 0.3f)).coerceIn(0f, 1f)
            if (a > 0f) {
                val mid = c.coerceIn(0f, 1f)
                val lo = (mid - 0.16f).coerceAtLeast(0f)
                val hi = (mid + 0.16f).coerceAtMost(1f)
                val clear = Color.White.copy(alpha = 0f)
                Text(
                    title,
                    style = TextStyle(
                        brush = Brush.horizontalGradient(
                            0f to clear, lo to clear, mid to Color.White.copy(alpha = a), hi to clear, 1f to clear
                        ),
                        fontSize = 32.sp, fontWeight = FontWeight.Bold
                    )
                )
            }
        }
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
