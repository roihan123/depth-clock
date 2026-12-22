package com.roihan.depthclock.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roihan.depthclock.model.ClockColorPresets
import com.roihan.depthclock.model.ClockEffect
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.model.ClockStyle
import com.roihan.depthclock.model.ColorSwatch
import com.roihan.depthclock.render.DepthClockRenderer
import com.roihan.depthclock.render.RenderAssets
import com.roihan.depthclock.ui.icons.AppIcons
import java.util.Calendar
import kotlin.math.roundToInt

enum class InfoTopic(val title: String, val body: String) {
    CUTOUT(
        title = "Cutout",
        body = "Optional transparent PNG of your foreground subject. Export it at the same full frame as your background photo so it aligns pixel-perfectly in front of the clock."
    ),
    EFFECT(
        title = "Effect",
        body = "Liquid Glass refracts a frosted blur of your background inside the digits with a specular rim. Solid, Outline, and Gradient offer cleaner or bolder alternatives."
    ),
    GLASS_INTENSITY(
        title = "Glass",
        body = "Controls the frost blur depth, tint opacity, and specular edge strength of the liquid glass clock."
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepthClockEditorScreen(
    settings: ClockSettings,
    assets: RenderAssets,
    renderer: DepthClockRenderer,
    is24Hour: Boolean,
    timeTickMillis: Long,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    onPickCutout: () -> Unit,
    onClearCutout: () -> Unit,
    onStyleSelected: (ClockStyle) -> Unit,
    onEffectSelected: (ClockEffect) -> Unit,
    onSizeChanged: (Float) -> Unit,
    onYPositionChanged: (Float) -> Unit,
    onIntensityChanged: (Float) -> Unit,
    onColorSelected: (Int) -> Unit,
    onApplyWallpaper: () -> Unit
) {
    var activeInfoTopic by remember { mutableStateOf<InfoTopic?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top: Live 9:20 phone preview (matches Redmi Note 14 5G aspect ratio)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.46f)
                    .padding(top = 12.dp, bottom = 12.dp, start = 20.dp, end = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                PhoneLivePreview(
                    settings = settings,
                    assets = assets,
                    renderer = renderer,
                    is24Hour = is24Hour,
                    timeTickMillis = timeTickMillis
                )
            }

            // Bottom: Compact controls panel with tonal separation & generous whitespace
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.54f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // 1. Media triggers: Background & Cutout
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MediaPickerTile(
                                modifier = Modifier.weight(1f),
                                label = "Background",
                                icon = AppIcons.Photo,
                                isActive = settings.hasBackground,
                                onClick = onPickBackground,
                                onClear = if (settings.hasBackground) onClearBackground else null,
                                onInfoClick = null
                            )
                            MediaPickerTile(
                                modifier = Modifier.weight(1f),
                                label = "Cutout",
                                icon = AppIcons.Layers,
                                isActive = settings.hasCutout,
                                onClick = onPickCutout,
                                onClear = if (settings.hasCutout) onClearCutout else null,
                                onInfoClick = { activeInfoTopic = InfoTopic.CUTOUT }
                            )
                        }

                        // 2. Clock Style
                        ControlGroup(title = "Clock Style") {
                            SegmentedPillRow(
                                items = ClockStyle.entries,
                                selected = settings.style,
                                labelFor = { it.label },
                                onSelect = onStyleSelected
                            )
                        }

                        // 3. Effect
                        ControlGroup(
                            title = "Effect",
                            onInfoClick = { activeInfoTopic = InfoTopic.EFFECT }
                        ) {
                            SegmentedPillRow(
                                items = ClockEffect.entries,
                                selected = settings.effect,
                                labelFor = { it.label },
                                onSelect = onEffectSelected
                            )
                        }

                        // 4. Sliders
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompactSliderRow(
                                label = "Size",
                                value = settings.sizeFactor,
                                valueRange = ClockSettings.MIN_SIZE..ClockSettings.MAX_SIZE,
                                displayValue = "${(settings.sizeFactor * 100f).roundToInt()}%",
                                onValueChange = onSizeChanged
                            )
                            CompactSliderRow(
                                label = "Position",
                                value = settings.yPosition,
                                valueRange = ClockSettings.MIN_Y_POSITION..ClockSettings.MAX_Y_POSITION,
                                displayValue = "${(settings.yPosition * 100f).roundToInt()}%",
                                onValueChange = onYPositionChanged
                            )
                            CompactSliderRow(
                                label = if (settings.effect.isGlassEffect) "Glass" else "Opacity",
                                value = settings.intensity,
                                valueRange = ClockSettings.MIN_INTENSITY..ClockSettings.MAX_INTENSITY,
                                displayValue = "${(settings.intensity * 100f).roundToInt()}%",
                                onInfoClick = if (settings.effect.isGlassEffect) {
                                    { activeInfoTopic = InfoTopic.GLASS_INTENSITY }
                                } else {
                                    null
                                },
                                onValueChange = onIntensityChanged
                            )
                        }

                        // 5. Color Swatches
                        ControlGroup(title = "Color") {
                            ColorSwatchRow(
                                swatches = ClockColorPresets.swatches,
                                selectedArgb = settings.colorArgb,
                                onSelect = onColorSelected
                            )
                        }
                    }

                    // 6. Primary Apply CTA
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = onApplyWallpaper,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            elevation = ButtonDefaults.buttonElevation(
                                defaultElevation = 0.dp,
                                pressedElevation = 0.dp
                            )
                        ) {
                            Text(
                                text = "Apply",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    val topic = activeInfoTopic
    if (topic != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeInfoTopic = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = topic.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = topic.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun PhoneLivePreview(
    settings: ClockSettings,
    assets: RenderAssets,
    renderer: DepthClockRenderer,
    is24Hour: Boolean,
    timeTickMillis: Long
) {
    val previewShape = RoundedCornerShape(24.dp)

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .aspectRatio(9f / 20f)
            .shadow(
                elevation = 14.dp,
                shape = previewShape,
                ambientColor = Color.Black.copy(alpha = 0.25f),
                spotColor = Color.Black.copy(alpha = 0.30f)
            )
            .clip(previewShape)
            .background(Color(0xFF0A101F))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read timeTickMillis so Compose redraws on each minute tick
            val calendar = Calendar.getInstance().apply {
                timeInMillis = timeTickMillis
            }
            drawIntoCanvas { canvas ->
                renderer.draw(
                    canvas = canvas.nativeCanvas,
                    width = size.width.roundToInt(),
                    height = size.height.roundToInt(),
                    settings = settings,
                    assets = assets,
                    is24Hour = is24Hour,
                    calendar = calendar
                )
            }
        }
    }
}

@Composable
private fun MediaPickerTile(
    modifier: Modifier = Modifier,
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
    onClear: (() -> Unit)?,
    onInfoClick: (() -> Unit)?
) {
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isActive) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 13.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onInfoClick != null) {
            SubtleInfoButton(onClick = onInfoClick)
        }
        if (onClear != null) {
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = "Clear $label",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        } else if (onInfoClick == null) {
            Spacer(modifier = Modifier.width(6.dp))
        }
    }
}

@Composable
private fun ControlGroup(
    title: String,
    onInfoClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onInfoClick != null) {
                SubtleInfoButton(onClick = onInfoClick)
            }
        }
        content()
    }
}

@Composable
private fun <T> SegmentedPillRow(
    items: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            val pillBg = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                Color.Transparent
            }
            val textColor = if (isSelected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pillBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(item) }
                    )
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelFor(item),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onInfoClick: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onInfoClick != null) {
                SubtleInfoButton(onClick = onInfoClick)
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = displayValue,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    }
}

@Composable
private fun ColorSwatchRow(
    swatches: List<ColorSwatch>,
    selectedArgb: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatches.forEach { swatch ->
            val isSelected = swatch.argb == selectedArgb
            val swatchColor = Color(swatch.argb)
            val isLightSwatch =
                (0.299f * swatchColor.red + 0.587f * swatchColor.green + 0.114f * swatchColor.blue) > 0.7f

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .then(
                        if (isSelected) {
                            Modifier.border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape
                            )
                        } else {
                            Modifier
                        }
                    )
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .then(
                        if (!isSelected && isLightSwatch) {
                            Modifier.border(
                                width = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clickable(
                        role = Role.RadioButton,
                        onClick = { onSelect(swatch.argb) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = swatch.name,
                        tint = if (isLightSwatch) Color(0xFF111318) else Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtleInfoButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(26.dp)
    ) {
        Icon(
            imageVector = AppIcons.Info,
            contentDescription = "Info",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.size(15.dp)
        )
    }
}
