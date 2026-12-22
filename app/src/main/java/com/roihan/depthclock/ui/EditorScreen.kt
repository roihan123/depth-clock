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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roihan.depthclock.model.ClockColorPresets
import com.roihan.depthclock.model.ClockEffect
import com.roihan.depthclock.model.ClockLayout
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.model.ClockStyle
import com.roihan.depthclock.model.ColorSwatch
import com.roihan.depthclock.model.DisplayMode
import com.roihan.depthclock.render.ClockTypefaces
import com.roihan.depthclock.render.DepthClockRenderer
import com.roihan.depthclock.render.RenderAssets
import com.roihan.depthclock.ui.icons.AppIcons
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private enum class EditorTab(val label: String) {
    LAYERS("Layers"),
    STYLE("Style"),
    EFFECT("Effect"),
    SHAPE("Shape")
}

private enum class ColorSlot(val label: String) {
    PRIMARY("Top"),
    SECONDARY("Bottom")
}

enum class InfoTopic(val title: String, val body: String) {
    CUTOUT(
        title = "Cutout",
        body = "Optional transparent PNG of your foreground subject. Export it at the same full frame as your background photo so it aligns pixel-perfectly in front of the clock."
    ),
    DISPLAY_MODE(
        title = "Avoid Double Lock Clocks",
        body = "Android draws the system lock screen clock above all live wallpapers, so third-party apps cannot delete it directly.\n\n• On HyperOS / Xiaomi: open Themes → search a blank/transparent Lock Style (or long-press the lock screen → Customize to minimize the default clock), then keep Display set to Both or Lock.\n• Or set Display to Home to hide Depth Clock while locked so you never see two clocks at once."
    ),
    EFFECT(
        title = "Effect",
        body = "Liquid and Crystal refract a frosted blur of your background inside the digits. Gradient and Duotone blend smooth vertical tones; Glow adds a luminous halo."
    ),
    SHAPE(
        title = "Shape & Vertical Stretch",
        body = "Stretch Height up to 2.20× for tall editorial lock-screen numerals behind portraits, or fine-tune Width, Spacing, Position, and Tilt. Strokes and glass rims stay crisp at every stretch."
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepthClockEditorScreen(
    settings: ClockSettings,
    assets: RenderAssets,
    renderer: DepthClockRenderer,
    typefaces: ClockTypefaces,
    is24Hour: Boolean,
    timeTickMillis: Long,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    onPickCutout: () -> Unit,
    onClearCutout: () -> Unit,
    onDisplayModeSelected: (DisplayMode) -> Unit,
    onStyleSelected: (ClockStyle) -> Unit,
    onLayoutSelected: (ClockLayout) -> Unit,
    onEffectSelected: (ClockEffect) -> Unit,
    onSizeChanged: (Float) -> Unit,
    onScaleYChanged: (Float) -> Unit,
    onScaleXChanged: (Float) -> Unit,
    onLetterSpacingChanged: (Float) -> Unit,
    onYPositionChanged: (Float) -> Unit,
    onXOffsetChanged: (Float) -> Unit,
    onTiltChanged: (Float) -> Unit,
    onResetShape: () -> Unit,
    onIntensityChanged: (Float) -> Unit,
    onStrokeStrengthChanged: (Float) -> Unit,
    onShadowDepthChanged: (Float) -> Unit,
    onColorSelected: (Int) -> Unit,
    onSecondaryColorSelected: (Int) -> Unit,
    onApplyWallpaper: () -> Unit
) {
    var activeTab by remember { mutableStateOf(EditorTab.LAYERS) }
    var activeInfoTopic by remember { mutableStateOf<InfoTopic?>(null) }
    var activeColorSlot by remember { mutableStateOf(ColorSlot.PRIMARY) }
    var showColorPickerSheet by remember { mutableStateOf(false) }

    val editingSecondary = settings.effect.usesSecondaryColor && activeColorSlot == ColorSlot.SECONDARY
    val activeColorArgb = if (editingSecondary) settings.secondaryColorArgb else settings.colorArgb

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
            // Top: Live 9:20 phone preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.45f)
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

            // Bottom: Compact 4-tab editor dock + Apply CTA
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.55f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Clean borderless 4-tab bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
                    ) {
                        SegmentedPillRow(
                            items = EditorTab.entries,
                            selected = activeTab,
                            labelFor = { it.label },
                            onSelect = { activeTab = it }
                        )
                    }

                    // Active tab content
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (activeTab) {
                            EditorTab.LAYERS -> LayersTabContent(
                                settings = settings,
                                onPickBackground = onPickBackground,
                                onClearBackground = onClearBackground,
                                onPickCutout = onPickCutout,
                                onClearCutout = onClearCutout,
                                onDisplayModeSelected = onDisplayModeSelected,
                                onInfoClick = { activeInfoTopic = it }
                            )
                            EditorTab.STYLE -> StyleTabContent(
                                settings = settings,
                                typefaces = typefaces,
                                onLayoutSelected = onLayoutSelected,
                                onStyleSelected = onStyleSelected
                            )
                            EditorTab.EFFECT -> EffectTabContent(
                                settings = settings,
                                activeColorSlot = activeColorSlot,
                                activeColorArgb = activeColorArgb,
                                onColorSlotSelected = { activeColorSlot = it },
                                onEffectSelected = onEffectSelected,
                                onPresetColorSelected = { argb ->
                                    if (editingSecondary) {
                                        onSecondaryColorSelected(argb)
                                    } else {
                                        onColorSelected(argb)
                                    }
                                },
                                onOpenCustomColorPicker = { showColorPickerSheet = true },
                                onIntensityChanged = onIntensityChanged,
                                onStrokeStrengthChanged = onStrokeStrengthChanged,
                                onShadowDepthChanged = onShadowDepthChanged,
                                onInfoClick = { activeInfoTopic = it }
                            )
                            EditorTab.SHAPE -> ShapeTabContent(
                                settings = settings,
                                onSizeChanged = onSizeChanged,
                                onScaleYChanged = onScaleYChanged,
                                onScaleXChanged = onScaleXChanged,
                                onLetterSpacingChanged = onLetterSpacingChanged,
                                onYPositionChanged = onYPositionChanged,
                                onXOffsetChanged = onXOffsetChanged,
                                onTiltChanged = onTiltChanged,
                                onResetShape = onResetShape,
                                onInfoClick = { activeInfoTopic = it }
                            )
                        }
                    }

                    // Anchored Apply primary button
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
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp)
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

    if (showColorPickerSheet) {
        ColorPickerSheet(
            title = if (editingSecondary) "Bottom Color" else "Clock Color",
            initialColorArgb = activeColorArgb,
            onColorChanged = { argb ->
                if (editingSecondary) {
                    onSecondaryColorSelected(argb)
                } else {
                    onColorSelected(argb)
                }
            },
            onDismiss = { showColorPickerSheet = false }
        )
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
private fun LayersTabContent(
    settings: ClockSettings,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    onPickCutout: () -> Unit,
    onClearCutout: () -> Unit,
    onDisplayModeSelected: (DisplayMode) -> Unit,
    onInfoClick: (InfoTopic) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ControlGroup(title = "Images") {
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
                    onInfoClick = { onInfoClick(InfoTopic.CUTOUT) }
                )
            }
        }

        ControlGroup(
            title = "Display Clock On",
            onInfoClick = { onInfoClick(InfoTopic.DISPLAY_MODE) }
        ) {
            SegmentedPillRow(
                items = DisplayMode.entries,
                selected = settings.displayMode,
                labelFor = { it.label },
                onSelect = onDisplayModeSelected
            )
        }
    }
}

@Composable
private fun StyleTabContent(
    settings: ClockSettings,
    typefaces: ClockTypefaces,
    onLayoutSelected: (ClockLayout) -> Unit,
    onStyleSelected: (ClockStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ControlGroup(title = "Layout") {
            SegmentedPillRow(
                items = ClockLayout.entries,
                selected = settings.layout,
                labelFor = { it.label },
                onSelect = onLayoutSelected
            )
        }

        ControlGroup(title = "Typeface") {
            val rows = ClockStyle.entries.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { style ->
                            val family = remember(style) { typefaces.composeFamilyForStyle(style) }
                            TypefaceOptionTile(
                                modifier = Modifier.weight(1f),
                                label = style.label,
                                fontFamily = family,
                                isSelected = style == settings.style,
                                onClick = { onStyleSelected(style) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectTabContent(
    settings: ClockSettings,
    activeColorSlot: ColorSlot,
    activeColorArgb: Int,
    onColorSlotSelected: (ColorSlot) -> Unit,
    onEffectSelected: (ClockEffect) -> Unit,
    onPresetColorSelected: (Int) -> Unit,
    onOpenCustomColorPicker: () -> Unit,
    onIntensityChanged: (Float) -> Unit,
    onStrokeStrengthChanged: (Float) -> Unit,
    onShadowDepthChanged: (Float) -> Unit,
    onInfoClick: (InfoTopic) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ControlGroup(
            title = "Finish",
            onInfoClick = { onInfoClick(InfoTopic.EFFECT) }
        ) {
            val rows = ClockEffect.entries.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowItems.forEach { effect ->
                            val selected = effect == settings.effect
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        }
                                    )
                                    .clickable(
                                        role = Role.RadioButton,
                                        onClick = { onEffectSelected(effect) }
                                    )
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = effect.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat(4 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (settings.effect.usesSecondaryColor) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        ColorSlot.entries.forEach { slot ->
                            val selected = slot == activeColorSlot
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                    )
                                    .clickable(onClick = { onColorSlotSelected(slot) })
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = slot.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            ColorSwatchRow(
                swatches = ClockColorPresets.swatches,
                selectedArgb = activeColorArgb,
                onSelectPreset = onPresetColorSelected,
                onOpenCustomPicker = onOpenCustomColorPicker
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactSliderRow(
                label = if (settings.effect.isGlassEffect) "Glass" else "Opacity",
                value = settings.intensity,
                valueRange = ClockSettings.MIN_INTENSITY..ClockSettings.MAX_INTENSITY,
                displayValue = "${(settings.intensity * 100f).roundToInt()}%",
                onValueChange = onIntensityChanged
            )
            CompactSliderRow(
                label = settings.effect.strokeSliderLabel,
                value = settings.strokeStrength,
                valueRange = ClockSettings.MIN_STROKE..ClockSettings.MAX_STROKE,
                displayValue = "${(settings.strokeStrength * 100f).roundToInt()}%",
                onValueChange = onStrokeStrengthChanged
            )
            CompactSliderRow(
                label = "Shadow",
                value = settings.shadowDepth,
                valueRange = ClockSettings.MIN_SHADOW..ClockSettings.MAX_SHADOW,
                displayValue = "${(settings.shadowDepth * 100f).roundToInt()}%",
                onValueChange = onShadowDepthChanged
            )
        }
    }
}

@Composable
private fun ShapeTabContent(
    settings: ClockSettings,
    onSizeChanged: (Float) -> Unit,
    onScaleYChanged: (Float) -> Unit,
    onScaleXChanged: (Float) -> Unit,
    onLetterSpacingChanged: (Float) -> Unit,
    onYPositionChanged: (Float) -> Unit,
    onXOffsetChanged: (Float) -> Unit,
    onTiltChanged: (Float) -> Unit,
    onResetShape: () -> Unit,
    onInfoClick: (InfoTopic) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Transform",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SubtleInfoButton(onClick = { onInfoClick(InfoTopic.SHAPE) })
            Spacer(modifier = Modifier.weight(1f))
            if (settings.hasCustomShape) {
                TextButton(
                    onClick = onResetShape,
                    modifier = Modifier.height(28.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        CompactSliderRow(
            label = "Size",
            value = settings.sizeFactor,
            valueRange = ClockSettings.MIN_SIZE..ClockSettings.MAX_SIZE,
            displayValue = "${(settings.sizeFactor * 100f).roundToInt()}%",
            onValueChange = onSizeChanged
        )
        CompactSliderRow(
            label = "Height",
            value = settings.scaleY,
            valueRange = ClockSettings.MIN_SCALE_Y..ClockSettings.MAX_SCALE_Y,
            displayValue = String.format(Locale.US, "%.2f×", settings.scaleY),
            onValueChange = onScaleYChanged
        )
        CompactSliderRow(
            label = "Width",
            value = settings.scaleX,
            valueRange = ClockSettings.MIN_SCALE_X..ClockSettings.MAX_SCALE_X,
            displayValue = String.format(Locale.US, "%.2f×", settings.scaleX),
            onValueChange = onScaleXChanged
        )
        CompactSliderRow(
            label = "Spacing",
            value = settings.letterSpacing,
            valueRange = ClockSettings.MIN_LETTER_SPACING..ClockSettings.MAX_LETTER_SPACING,
            displayValue = String.format(Locale.US, "%+.0f", settings.letterSpacing * 100f),
            onValueChange = onLetterSpacingChanged
        )
        CompactSliderRow(
            label = "Position Y",
            value = settings.yPosition,
            valueRange = ClockSettings.MIN_Y_POSITION..ClockSettings.MAX_Y_POSITION,
            displayValue = "${(settings.yPosition * 100f).roundToInt()}%",
            onValueChange = onYPositionChanged
        )
        CompactSliderRow(
            label = "Position X",
            value = settings.xOffset,
            valueRange = ClockSettings.MIN_X_OFFSET..ClockSettings.MAX_X_OFFSET,
            displayValue = String.format(Locale.US, "%+.0f%%", settings.xOffset * 100f),
            onValueChange = onXOffsetChanged
        )
        CompactSliderRow(
            label = "Tilt",
            value = settings.tiltDegrees,
            valueRange = ClockSettings.MIN_TILT..ClockSettings.MAX_TILT,
            displayValue = String.format(Locale.US, "%+.0f°", settings.tiltDegrees),
            onValueChange = onTiltChanged
        )
    }
}

@Composable
private fun TypefaceOptionTile(
    modifier: Modifier = Modifier,
    label: String,
    fontFamily: FontFamily,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val primaryText = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryText = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "12:34",
            fontFamily = fontFamily,
            fontSize = 18.sp,
            color = primaryText,
            maxLines = 1
        )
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
                    calendar = calendar,
                    showClock = true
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
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pillBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(item) }
                    )
                    .padding(horizontal = 4.dp, vertical = 7.dp),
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
    onSelectPreset: (Int) -> Unit,
    onOpenCustomPicker: () -> Unit
) {
    val isCustomSelected = swatches.none { it.argb == selectedArgb }
    val spectrumBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color(0xFFFF3B30),
                Color(0xFFFFCC00),
                Color(0xFF34C759),
                Color(0xFF00C7BE),
                Color(0xFF007AFF),
                Color(0xFFAF52DE),
                Color(0xFFFF3B30)
            )
        )
    }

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
                        onClick = { onSelectPreset(swatch.argb) }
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

        // Full-spectrum custom color wheel trigger (supports any 24-bit RGB color)
        val activeColor = Color(selectedArgb)
        val isCustomLight =
            (0.299f * activeColor.red + 0.587f * activeColor.green + 0.114f * activeColor.blue) > 0.7f
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .border(
                    width = if (isCustomSelected) 2.5.dp else 2.dp,
                    brush = spectrumBrush,
                    shape = CircleShape
                )
                .padding(3.5.dp)
                .clip(CircleShape)
                .background(
                    if (isCustomSelected) activeColor else MaterialTheme.colorScheme.surfaceContainerLow
                )
                .clickable(
                    role = Role.Button,
                    onClick = onOpenCustomPicker
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isCustomSelected) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = "Custom color",
                    tint = if (isCustomLight) Color(0xFF111318) else Color.White,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
