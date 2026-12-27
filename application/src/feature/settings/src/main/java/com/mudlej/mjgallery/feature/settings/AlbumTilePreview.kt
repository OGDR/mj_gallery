package com.mudlej.mjgallery.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mudlej.mjgallery.design.MjCorners
import com.mudlej.mjgallery.design.MjMediaOverlay
import com.mudlej.mjgallery.design.MjOverlayPill
import com.mudlej.mjgallery.design.mjGlow
import com.mudlej.mjgallery.preferences.AlbumCovers
import com.mudlej.mjgallery.preferences.PinnedMarker
import java.text.NumberFormat

@Composable
internal fun AlbumTilePreview(
    name: String,
    brush: Brush,
    covers: AlbumCovers,
    modifier: Modifier = Modifier,
    marker: PinnedMarker? = null,
    count: Int? = null,
) {
    val density = LocalDensity.current
    var width by remember { mutableIntStateOf(0) }
    val tileWidth = with(density) { width.toDp() }
    val shape = MjCorners.cover(tileWidth * minOf(1f, 1f / covers.shape.ratio), covers.corners.roundness)
    val nameStyle = if (tileWidth >= 96.dp) MaterialTheme.typography.titleSmallEmphasized
        else MaterialTheme.typography.labelMediumEmphasized
    val inset = if (tileWidth >= 96.dp) 10.dp else 6.dp
    val glow = if (marker == PinnedMarker.GLOW) Modifier.mjGlow(shape, MaterialTheme.colorScheme.primary, fullSize = tileWidth) else Modifier
    var captionHeight by remember { mutableIntStateOf(0) }
    Box(
        modifier.aspectRatio(covers.shape.ratio)
            .onSizeChanged { width = it.width }.then(glow).clip(shape)
            .background(brush)
            .drawWithCache {
                val solidTop = (size.height - captionHeight).coerceIn(0f, size.height)
                val scrimTop = (solidTop - SCRIM_FADE.toPx()).coerceAtLeast(0f)
                val scrim = Brush.verticalGradient(listOf(Color.Transparent, SCRIM), startY = scrimTop, endY = solidTop)
                onDrawBehind { drawRect(scrim, Offset(0f, scrimTop), Size(size.width, size.height - scrimTop)) }
            },
        contentAlignment = Alignment.BottomStart,
    ) {
        if (count != null) {
            val locale = LocalConfiguration.current.locales[0]
            MjOverlayPill(NumberFormat.getIntegerInstance(locale).format(count), Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        val glyph = with(density) { nameStyle.fontSize.toDp() } * 0.9f
        Row(
            Modifier.onSizeChanged { captionHeight = it.height }.padding(start = inset, end = inset, bottom = inset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(name, Modifier.weight(1f, fill = false),
                style = nameStyle, color = MjMediaOverlay.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (marker == PinnedMarker.PIN) {
                Icon(Icons.Rounded.PushPin, null, Modifier.size(glyph), tint = MjMediaOverlay.content)
            }
        }
    }
}

private val SCRIM = Color.Black.copy(alpha = 0.62f)
private val SCRIM_FADE = 24.dp
