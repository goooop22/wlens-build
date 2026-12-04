package com.wannoous.wlens.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.runtime.remember
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.SolidColor
import com.wannoous.wlens.R

private val brandColors = mapOf(
    "facebook" to Color(0xFF1877F2),
    "telegram" to Color(0xFF26A5E4),
    "whatsapp" to Color(0xFF25D366),
    "youtube" to Color(0xFFFF0000)
)

@Composable
fun LogoIcon(name: String, color: Color, modifier: Modifier = Modifier) {
    val pathData = Logos.paths[name] ?: return
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier = modifier) {
        val scale = size.minDimension / 24f
        withTransform({ scale(scale, scale, pivot = Offset.Zero) }) {
            drawPath(path, brush = SolidColor(color))
        }
    }
}

@Composable
fun DeveloperScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp)) {
            androidx.compose.material3.IconButton(onClick = onBack) {
                androidx.compose.material3.Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = MaterialTheme.colorScheme.onBackground)
            }
            Text("المطور", fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            DeveloperSection()
            Spacer(Modifier.height(28.dp))
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 44.dp, vertical = 10.dp).background(Color.Black, RoundedCornerShape(16.dp))) {
                Image(
                    painter = painterResource(R.drawable.wlens_wordmark),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)
                )
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Brand logos in their own colours (Simple Icons paths): Instagram gradient, TikTok cyan/red/white, Facebook white f on the blue disc, X / GitHub / Threads white. */
@Composable
fun BrandLogo(name: String, modifier: Modifier = Modifier) {
    val pathData = Logos.paths[name] ?: return
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier = modifier) {
        val sc = size.minDimension / 24f
        withTransform({ scale(sc, sc, pivot = Offset.Zero) }) {
            when (name) {
                "instagram" -> drawPath(path, brush = androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976), Color(0xFF962FBF), Color(0xFF4F5BD5)),
                    start = Offset(0f, 24f), end = Offset(24f, 0f)))
                "tiktok" -> {
                    withTransform({ translate(-0.7f, -0.7f) }) { drawPath(path, brush = SolidColor(Color(0xFF25F4EE))) }
                    withTransform({ translate(0.7f, 0.7f) }) { drawPath(path, brush = SolidColor(Color(0xFFFE2C55))) }
                    drawPath(path, brush = SolidColor(Color.White))
                }
                "facebook" -> {
                    drawCircle(Color.White, radius = 11f, center = Offset(12f, 12f))
                    drawPath(path, brush = SolidColor(Color(0xFF1877F2)))
                }
                "telegram" -> drawPath(path, brush = SolidColor(Color(0xFF26A5E4)))
                "whatsapp" -> drawPath(path, brush = SolidColor(Color(0xFF25D366)))
                "youtube" -> drawPath(path, brush = SolidColor(Color(0xFFFF0000)))
                else -> drawPath(path, brush = SolidColor(Color.White))
            }
        }
    }
}

@Composable
fun DeveloperSection() {
    val context = LocalContext.current
    fun open(u: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
        catch (e: Exception) { Toast.makeText(context, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show() }
    }
    val accent = Color(0xFF3D7FE8)
    val card = MaterialTheme.colorScheme.surfaceVariant
    val fg = MaterialTheme.colorScheme.onBackground

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(150.dp)
                .border(3.dp, accent, CircleShape)
                .padding(4.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.dev_skull),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
        Spacer(Modifier.height(18.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(accent.copy(alpha = 0.13f), RoundedCornerShape(22.dp))
                    .border(1.dp, accent, RoundedCornerShape(22.dp))
                    .clickable { open("https://linktr.ee/wannoous") }
                    .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)
            ) {
                Text("@Wannoous", color = accent, fontSize = 18.sp, textDecoration = TextDecoration.Underline)
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(26.dp))
        val rows = listOf(
            listOf("facebook" to "https://www.facebook.com/Wannoous", "instagram" to "https://www.instagram.com/Wannoous", "x" to "https://x.com/Wannoous"),
            listOf("telegram" to "https://t.me/Wannoous", "whatsapp" to "https://wa.me/Wannoous", "tiktok" to "https://www.tiktok.com/@Wannoous"),
            listOf("threads" to "https://www.threads.net/@Wannoous", "youtube" to "https://www.youtube.com/@Wannoous", "github" to "https://github.com/Wannoous")
        )
        for (r in rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for ((n, u) in r) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(78.dp)
                            .padding(5.dp)
                            .background(card, RoundedCornerShape(16.dp))
                            .clickable { open(u) }
                    ) {
                        BrandLogo(n, Modifier.size(38.dp))
                    }
                }
            }
        }
    }
}
