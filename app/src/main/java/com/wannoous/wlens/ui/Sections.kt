package com.wannoous.wlens.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.wannoous.wlens.R
import com.wannoous.wlens.data.Collection
import com.wannoous.wlens.data.Shot

object Sec {
    const val FAV = "favorites"
    val APPS = listOf("whatsapp", "telegram", "messenger", "fblite")

    fun isApp(k: String) = k in APPS

    /** Saved order first (only keys still present), then any new keys in default order. */
    fun order(saved: List<String>, base: List<String>): List<String> =
        saved.filter { it in base }.distinct() + base.filter { it !in saved }

    /** True when a shot belongs to a locked section. */
    fun hidden(s: Shot, locked: Set<String>): Boolean =
        locked.isNotEmpty() && ((s.category != null && s.category in locked) || (s.starred && FAV in locked))

    fun tint(k: String): Color = when (k) {
        "whatsapp" -> Color(0xFF173A2C)
        "telegram" -> Color(0xFF173452)
        "messenger" -> Color(0xFF2B2260)
        "fblite" -> Color(0xFF16316B)
        else -> Color(0xFF2A2D3A)
    }
}

@Composable
fun sectionName(key: String, collections: List<Collection>): String {
    val c = collections.firstOrNull { it.key == key }
    return if (c != null && c.custom) c.nameAr else collectionLabel(key)
}
