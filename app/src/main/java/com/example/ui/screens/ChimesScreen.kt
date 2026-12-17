package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChimeScheduleConfig
import kotlin.math.roundToInt

@Composable
fun ChimesScreen(
    config: ChimeScheduleConfig,
    nextChimeEpochMillis: Long,
    onUpdateConfig: (ChimeScheduleConfig) -> Unit,
    onPreviewChime: (Boolean) -> Unit
) {
    var minSlider by remember(config.minIntervalMinutes) {
        mutableFloatStateOf(config.minIntervalMinutes.toFloat())
    }
    var maxSlider by remember(config.maxIntervalMinutes) {
        mutableFloatStateOf(config.maxIntervalMinutes.toFloat())
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.chimes_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.chimes_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Atmospheric Master Switch Card
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (config.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(26.dp)
                    )
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(116.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_sanctuary_hero_1797517631716),
                            contentDescription = "Mindful singing bowl atmosphere",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.25f),
                                        1f to MaterialTheme.colorScheme.surfaceContainer
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.chimes_enable_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Switch(
                                checked = config.enabled,
                                onCheckedChange = { enabled ->
                                    onUpdateConfig(config.copy(enabled = enabled))
                                },
                                modifier = Modifier.testTag("chimes_master_switch")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, bottom = 16.dp, top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (config.enabled && nextChimeEpochMillis > 0L) {
                                "Active · Random chime every ${formatDurationLabel(config.minIntervalMinutes)}–${formatDurationLabel(config.maxIntervalMinutes)} between ${formatHour(config.startHour)} and ${formatHour(config.endHour)}"
                            } else {
                                stringResource(R.string.chimes_inactive_status)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (config.enabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Random Interval Range Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(24.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.chimes_interval_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Quick Presets matching user prompt examples (20m-1h, 30m-90m, 1h-2h)
                    val intervalPresets = listOf(
                        Triple(20, 60, "20m – 1h"),
                        Triple(30, 90, "30m – 90m"),
                        Triple(60, 120, "1h – 2h")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        intervalPresets.forEach { (minP, maxP, label) ->
                            val selected = config.minIntervalMinutes == minP && config.maxIntervalMinutes == maxP
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    minSlider = minP.toFloat()
                                    maxSlider = maxP.toFloat()
                                    onUpdateConfig(
                                        config.copy(
                                            minIntervalMinutes = minP,
                                            maxIntervalMinutes = maxP
                                        )
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("chime_preset_${minP}_${maxP}")
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Minimum gap",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatDurationLabel(minSlider.roundToInt()),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Slider(
                            value = minSlider,
                            onValueChange = { value ->
                                val snapped = (value / 5f).roundToInt() * 5
                                minSlider = snapped.coerceIn(10, 180).toFloat()
                                if (maxSlider < minSlider + 10f) {
                                    maxSlider = (minSlider + 10f).coerceAtMost(240f)
                                }
                            },
                            onValueChangeFinished = {
                                onUpdateConfig(
                                    config.copy(
                                        minIntervalMinutes = minSlider.roundToInt(),
                                        maxIntervalMinutes = maxSlider.roundToInt()
                                    )
                                )
                            },
                            valueRange = 10f..180f,
                            modifier = Modifier.testTag("chime_min_slider")
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Maximum gap",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatDurationLabel(maxSlider.roundToInt()),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Slider(
                            value = maxSlider,
                            onValueChange = { value ->
                                val snapped = (value / 5f).roundToInt() * 5
                                maxSlider = snapped.coerceIn(20, 240).toFloat()
                                if (minSlider > maxSlider - 10f) {
                                    minSlider = (maxSlider - 10f).coerceAtLeast(10f)
                                }
                            },
                            onValueChangeFinished = {
                                onUpdateConfig(
                                    config.copy(
                                        minIntervalMinutes = minSlider.roundToInt(),
                                        maxIntervalMinutes = maxSlider.roundToInt()
                                    )
                                )
                            },
                            valueRange = 20f..240f,
                            modifier = Modifier.testTag("chime_max_slider")
                        )
                    }
                }
            }

            // Daytime Active Window Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(24.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.chimes_window_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = "Chimes stay quiet outside these hours so late nights remain undisturbed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HourStepperBox(
                            label = "Start",
                            hour = config.startHour,
                            onDecrement = {
                                val next = (config.startHour - 1).coerceAtLeast(0)
                                onUpdateConfig(config.copy(startHour = next))
                            },
                            onIncrement = {
                                val next = (config.startHour + 1).coerceAtMost(config.endHour - 1)
                                onUpdateConfig(config.copy(startHour = next))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        HourStepperBox(
                            label = "End",
                            hour = config.endHour,
                            onDecrement = {
                                val next = (config.endHour - 1).coerceAtLeast(config.startHour + 1)
                                onUpdateConfig(config.copy(endHour = next))
                            },
                            onIncrement = {
                                val next = (config.endHour + 1).coerceAtMost(23)
                                onUpdateConfig(config.copy(endHour = next))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Delivery Mode (Singing Bowl vs Silent Vibration) & Preview
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(24.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.chimes_delivery_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = !config.silentVibration,
                            onClick = { onUpdateConfig(config.copy(silentVibration = false)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.chimes_mode_bowl),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("chime_mode_bowl_chip")
                        )

                        FilterChip(
                            selected = config.silentVibration,
                            onClick = { onUpdateConfig(config.copy(silentVibration = true)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Vibration,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.chimes_mode_vibrate),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("chime_mode_vibrate_chip")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    FilledTonalButton(
                        onClick = { onPreviewChime(config.silentVibration) },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_chime_button")
                    ) {
                        Icon(
                            imageVector = if (config.silentVibration) Icons.Rounded.Vibration
                            else Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (config.silentVibration) "Test Silent Vibration Pulse"
                            else stringResource(R.string.chimes_preview)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HourStepperBox(
    label: String,
    hour: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onDecrement) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Decrease $label hour",
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = formatHour(hour),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onIncrement) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Increase $label hour",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private fun formatDurationLabel(minutes: Int): String {
    return when {
        minutes == 60 -> "1 hr"
        minutes == 120 -> "2 hr"
        minutes == 180 -> "3 hr"
        minutes > 60 && minutes % 60 == 0 -> "${minutes / 60} hr"
        minutes > 60 -> "${minutes / 60}h ${minutes % 60}m"
        else -> "$minutes min"
    }
}

private fun formatHour(hour24: Int): String {
    val h = hour24.coerceIn(0, 23)
    val suffix = if (h < 12) "AM" else "PM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return "$h12 $suffix"
}
