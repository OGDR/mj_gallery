package com.mudlej.mjgallery.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudlej.mjgallery.design.MjGroupPosition
import com.mudlej.mjgallery.design.MjSpacing
import com.mudlej.mjgallery.preferences.AlbumCoverCorners
import com.mudlej.mjgallery.preferences.AlbumCoverShape
import com.mudlej.mjgallery.preferences.AlbumCovers
import com.mudlej.mjgallery.preferences.PinnedMarker

@Composable
internal fun AlbumCoversSection(
    title: String,
    covers: AlbumCovers,
    enabled: Boolean,
    onChange: (AlbumCovers) -> Unit,
    position: MjGroupPosition,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsRow(
        position = position,
        modifier = modifier,
        interaction = Modifier.clickable(enabled = enabled, role = Role.Button) { open = true },
        trailing = { Icon(Icons.Rounded.UnfoldMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    ) {
        SettingsRowTitle(title)
        Text(
            text = stringResource(R.string.settings_album_covers_value, choiceLabelText(covers.shape), choiceLabelText(covers.corners)),
            style = MaterialTheme.typography.bodyMediumEmphasized,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (open) AlbumCoversDialog(title, covers, enabled) { changed ->
        open = false
        if (changed != covers) onChange(changed)
    }
}

@Composable
private fun AlbumCoversDialog(title: String, saved: AlbumCovers, enabled: Boolean, onClose: (AlbumCovers) -> Unit) {
    var shape by rememberSaveable { mutableStateOf(saved.shape) }
    var corners by rememberSaveable { mutableStateOf(saved.corners) }
    val draft = AlbumCovers(shape, corners)
    AlertDialog(
        onDismissRequest = { onClose(draft) },
        title = { Text(title, style = MaterialTheme.typography.headlineSmallEmphasized) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MjSpacing.md)) {
                CoversPreview(draft, Modifier.align(Alignment.CenterHorizontally))
                Column(verticalArrangement = Arrangement.spacedBy(MjSpacing.xs)) {
                    Text(stringResource(R.string.settings_album_covers_shape), style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(MjSpacing.xs)) {
                        AlbumCoverShape.entries.forEach { option ->
                            ShapeCard(option, option == shape, enabled, Modifier.weight(1f)) { shape = option }
                        }
                    }
                }
                CornersChoice(corners, enabled) { corners = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onClose(draft) }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.settings_done)) }
        },
        dismissButton = {
            TextButton(
                onClick = { AlbumCovers().let { shape = it.shape; corners = it.corners } },
                enabled = enabled && draft != AlbumCovers(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.settings_double_tap_reset)) }
        },
    )
}

@Composable
private fun CoversPreview(covers: AlbumCovers, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(PREVIEW_RATIO).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(MjSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumTilePreview(stringResource(R.string.settings_pinned_marker_preview_album),
            Brush.linearGradient(listOf(scheme.primary, scheme.tertiary)), covers, Modifier.weight(1f), PinnedMarker.PIN, 24)
        AlbumTilePreview(stringResource(R.string.settings_album_covers_preview_album),
            Brush.linearGradient(listOf(scheme.tertiary, scheme.secondary)), covers, Modifier.weight(1f), count = 8)
    }
}

@Composable
private fun ShapeCard(option: AlbumCoverShape, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val card = MaterialTheme.shapes.large
    Column(
        modifier
            .clip(card)
            .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh)
            .border(if (selected) BorderStroke(2.dp, scheme.primary) else BorderStroke(1.dp, scheme.outlineVariant), card)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .testTag("album-cover-${option.name}")
            .padding(horizontal = MjSpacing.xxs, vertical = MjSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MjSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(SHAPE_SIDE), contentAlignment = Alignment.Center) {
            val width = if (option == AlbumCoverShape.SQUARE) SHAPE_SIDE * 0.8f else SHAPE_SIDE * minOf(1f, option.ratio)
            Box(Modifier.size(width, width / option.ratio).background(scheme.primary, RoundedCornerShape(5.dp)))
        }
        val label = MaterialTheme.typography.titleSmall
        Text(choiceLabelText(option), style = label, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(10.sp, label.fontSize, 0.5.sp),
            color = if (selected) scheme.onSecondaryContainer else scheme.onSurface)
    }
}

@Composable
private fun CornersChoice(corners: AlbumCoverCorners, enabled: Boolean, onChange: (AlbumCoverCorners) -> Unit) {
    val label = stringResource(R.string.settings_album_covers_corners)
    val value = choiceLabelText(corners)
    val options = AlbumCoverCorners.entries
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(value, style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = corners.ordinal.toFloat(),
            onValueChange = { onChange(options[it.toInt().coerceIn(options.indices)]) },
            valueRange = 0f..options.lastIndex.toFloat(),
            steps = options.size - 2,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("album-cover-corners").semantics { contentDescription = "$label, $value" },
        )
    }
}

private val SHAPE_SIDE = 44.dp
private const val PREVIEW_RATIO = 1.5f
