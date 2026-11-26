package com.voidnullvalue.icseelocal.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.voidnullvalue.icseelocal.R

/**
 * CLICK VIGÍA brand header for the home screen: the panoramic artwork (1920x280) on
 * Android TV / TV Box and the compact strip (4:1) on phones. Decorative only — not
 * focusable, so the remote's first focus stays on the scan button.
 */
@Composable
fun BrandHeader(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val tv = remember { isTelevision(context) }
    val (res, ratio) = if (tv) R.drawable.click_vigia_cabecera_tv to (1920f / 280f)
    else R.drawable.click_vigia_compacto to (960f / 240f)
    Image(
        painter = painterResource(res),
        contentDescription = "CLICK VIGÍA by CLICK TV DIGITAL",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .aspectRatio(ratio),
    )
}
