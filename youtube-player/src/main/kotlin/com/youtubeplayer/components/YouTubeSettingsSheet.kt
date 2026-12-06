package com.youtubeplayer.components

import com.youtubeplayer.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class SettingsSheetPage {
    MAIN,
    QUALITY,
    PLAYBACK_SPEED,
    CAPTIONS,
}

/**
 * YouTube-style Material 3 [ModalBottomSheet] providing quick access to:
 * - Quality selection (Media3 auto-discovered tracks or custom quality hooks)
 * - Playback speed (`0.25x` .. `2x`, with `Normal` for `1.0x`)
 * - Captions / subtitles selection (Media3 text tracks or custom caption hooks)
 * - Audio mute toggle
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeSettingsBottomSheet(
    state: YouTubePlayerState,
    onDismiss: () -> Unit,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
) {
    if (!state.isSettingsSheetVisible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        YouTubeSettingsSheetContent(
            state = state,
            onDismiss = onDismiss,
            onQualitySelected = onQualitySelected,
            onCaptionSelected = onCaptionSelected,
        )
    }
}

@Composable
internal fun YouTubeSettingsSheetContent(
    state: YouTubePlayerState,
    onDismiss: () -> Unit,
    onQualitySelected: ((VideoQualityOption) -> Unit)? = null,
    onCaptionSelected: ((CaptionTrackOption) -> Unit)? = null,
    initialPage: SettingsSheetPage = SettingsSheetPage.MAIN,
) {
    var currentPage by remember { mutableStateOf(initialPage) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
    ) {
        when (currentPage) {
            SettingsSheetPage.MAIN -> {
                SettingsMenuItem(
                    icon = Icons.Rounded.HighQuality,
                    title = "Quality",
                    value = state.currentQuality.label,
                    onClick = { currentPage = SettingsSheetPage.QUALITY },
                )
                SettingsMenuItem(
                    icon = Icons.Rounded.Speed,
                    title = "Playback speed",
                    value = formatPlaybackSpeed(state.playbackSpeed),
                    onClick = { currentPage = SettingsSheetPage.PLAYBACK_SPEED },
                )
                SettingsMenuItem(
                    icon = Icons.Rounded.ClosedCaption,
                    title = "Captions",
                    value = state.currentCaption.label,
                    onClick = { currentPage = SettingsSheetPage.CAPTIONS },
                )
                SettingsMenuItem(
                    icon = if (state.isMuted) {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    title = "Audio",
                    value = if (state.isMuted) "Muted" else "On",
                    showChevron = false,
                    onClick = {
                        state.toggleMute()
                        onDismiss()
                    },
                )
            }

            SettingsSheetPage.QUALITY -> {
                SettingsSubPageHeader(
                    title = "Quality",
                    onBack = { currentPage = SettingsSheetPage.MAIN },
                )
                state.availableQualities.forEach { option ->
                    SettingsSelectableRow(
                        label = option.label,
                        selected = option.id == state.currentQuality.id,
                        onClick = {
                            state.selectQuality(option, onQualitySelected)
                            onDismiss()
                        },
                    )
                }
            }

            SettingsSheetPage.PLAYBACK_SPEED -> {
                SettingsSubPageHeader(
                    title = "Playback speed",
                    onBack = { currentPage = SettingsSheetPage.MAIN },
                )
                state.config.playbackSpeedOptions.forEach { speed ->
                    SettingsSelectableRow(
                        label = formatPlaybackSpeed(speed),
                        selected = kotlin.math.abs(speed - state.playbackSpeed) < 0.01f,
                        onClick = {
                            state.setSpeed(speed)
                            onDismiss()
                        },
                    )
                }
            }

            SettingsSheetPage.CAPTIONS -> {
                SettingsSubPageHeader(
                    title = "Captions",
                    onBack = { currentPage = SettingsSheetPage.MAIN },
                )
                state.availableCaptions.forEach { option ->
                    SettingsSelectableRow(
                        label = option.label,
                        selected = option.id == state.currentCaption.id,
                        onClick = {
                            state.selectCaption(option, onCaptionSelected)
                            onDismiss()
                        },
                    )
                }
                if (state.availableCaptions.size == 1) {
                    Text(
                        text = "No caption tracks found for this video.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuItem(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
    showChevron: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SettingsSubPageHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    HorizontalDivider()
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
private fun SettingsSelectableRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Spacer(modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
