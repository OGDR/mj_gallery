package com.mudlej.mjgallery.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.mudlej.mjgallery.design.MjGroupPosition
import com.mudlej.mjgallery.design.MjSpacing
import com.mudlej.mjgallery.preferences.AlbumCovers
import com.mudlej.mjgallery.preferences.PinnedMarker

@Composable
internal fun PinnedMarkerSection(
    title: String,
    marker: PinnedMarker,
    enabled: Boolean,
    onSelect: (PinnedMarker) -> Unit,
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
            text = choiceLabelText(marker),
            style = MaterialTheme.typography.bodyMediumEmphasized,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title, style = MaterialTheme.typography.headlineSmallEmphasized) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(MjSpacing.sm)) {
                    PinnedMarker.entries.forEach { style ->
                        MarkerStyleCard(style, style == marker, enabled, Modifier.weight(1f).fillMaxHeight()) {
                            open = false
                            if (style != marker) onSelect(style)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { open = false }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun MarkerStyleCard(
    style: PinnedMarker,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Column(
        modifier
            .clip(shape)
            .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh)
            .border(if (selected) BorderStroke(2.dp, scheme.primary) else BorderStroke(1.dp, scheme.outlineVariant), shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .testTag("pinned-marker-${style.name}")
            .padding(MjSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MjSpacing.sm),
    ) {
        Box(Modifier.padding(MjSpacing.xxs).align(Alignment.CenterHorizontally)) { PinnedTilePreview(style) }
        Text(choiceLabelText(style), style = MaterialTheme.typography.titleSmall,
            color = if (selected) scheme.onSecondaryContainer else scheme.onSurface)
    }
}

@Composable
private fun PinnedTilePreview(style: PinnedMarker) {
    val scheme = MaterialTheme.colorScheme
    AlbumTilePreview(
        name = stringResource(R.string.settings_pinned_marker_preview_album),
        brush = Brush.linearGradient(listOf(scheme.primary, scheme.tertiary)),
        covers = AlbumCovers(),
        modifier = Modifier.sizeIn(maxWidth = PreviewSize, maxHeight = PreviewSize),
        marker = style,
    )
}

private val PreviewSize = 96.dp
