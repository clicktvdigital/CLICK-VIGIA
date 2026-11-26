package com.voidnullvalue.icseelocal.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Neon cyan focus ring for TV remotes: high contrast on the dark UI, never purple. */
val NeonFocus = androidx.compose.ui.graphics.Color(0xFF00F5FF)

/**
 * Visible D-pad focus for Android TV / TV Box remotes (and keyboards on phones):
 * a thick brand-coloured ring plus a slight lift while this element, or a child of
 * it, holds key focus. With touch input nothing gets key focus, so the phone UI is
 * unchanged.
 *
 * Place it BEFORE `clickable`/`Surface` content in the chain so it observes the
 * focus of the element it decorates.
 */
fun Modifier.tvFocusRing(
    shape: Shape = RoundedCornerShape(18.dp),
    // Cyan-filled elements (brand gradient) need a ring that contrasts with cyan.
    ring: androidx.compose.ui.graphics.Color = NeonFocus,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { focused = it.hasFocus }
        .graphicsLayer {
            val s = if (focused) 1.03f else 1f
            scaleX = s
            scaleY = s
        }
        .then(if (focused) Modifier.border(3.dp, ring, shape) else Modifier)
}

/** True on Android TV / Google TV / leanback TV Boxes (UI mode TELEVISION or the leanback feature). */
fun isTelevision(context: android.content.Context): Boolean {
    if (com.voidnullvalue.icseelocal.BuildConfig.PROFILE_TV) return true
    val ui = context.getSystemService(android.content.Context.UI_MODE_SERVICE) as? android.app.UiModeManager
    if (ui?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) return true
    return context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
}
