package com.roihan.depthclock

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roihan.depthclock.data.ImageStorage
import com.roihan.depthclock.data.SettingsRepository
import com.roihan.depthclock.render.ClockTypefaces
import com.roihan.depthclock.render.DepthClockRenderer
import com.roihan.depthclock.render.FastBlur
import com.roihan.depthclock.render.RenderAssets
import com.roihan.depthclock.ui.DepthClockEditorScreen
import com.roihan.depthclock.ui.theme.DepthClockTheme
import com.roihan.depthclock.wallpaper.DepthClockWallpaperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var imageStorage: ImageStorage

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        settingsRepository = SettingsRepository(applicationContext)
        imageStorage = ImageStorage(applicationContext)

        syncStoredFileFlags()

        setContent {
            DepthClockTheme {
                DepthClockApp(
                    settingsRepository = settingsRepository,
                    imageStorage = imageStorage,
                    onApplyWallpaper = ::launchLiveWallpaperPicker
                )
            }
        }
    }

    override fun onDestroy() {
        if (::settingsRepository.isInitialized) {
            settingsRepository.release()
        }
        super.onDestroy()
    }

    private fun syncStoredFileFlags() {
        val current = settingsRepository.currentSettings()
        val hasBgFile = imageStorage.hasBackgroundFile()
        val hasCutoutFile = imageStorage.hasCutoutFile()
        if (current.hasBackground != hasBgFile) {
            settingsRepository.markBackgroundUpdated(hasBgFile)
        }
        if (current.hasCutout != hasCutoutFile) {
            settingsRepository.markCutoutUpdated(hasCutoutFile)
        }
    }

    private fun launchLiveWallpaperPicker() {
        val component = ComponentName(this, DepthClockWallpaperService::class.java)
        val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        }
        try {
            startActivity(directIntent)
        } catch (_: Exception) {
            runCatching {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            }.onFailure {
                Toast.makeText(
                    this,
                    "Open System Settings > Wallpaper > Live Wallpaper",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}

@Composable
private fun DepthClockApp(
    settingsRepository: SettingsRepository,
    imageStorage: ImageStorage,
    onApplyWallpaper: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()

    val typefaces = remember { ClockTypefaces(context) }
    val renderer = remember(typefaces) { DepthClockRenderer(typefaces) }
    var bgBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cutoutBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var blurredBackdrop by remember { mutableStateOf<Bitmap?>(null) }

    var timeTickMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var is24Hour by remember { mutableStateOf(DateFormat.is24HourFormat(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(context, lifecycleOwner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                timeTickMillis = System.currentTimeMillis()
                is24Hour = DateFormat.is24HourFormat(ctx)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                timeTickMillis = System.currentTimeMillis()
                is24Hour = DateFormat.is24HourFormat(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(settings.hasBackground, settings.backgroundVersion) {
        bgBitmap = withContext(Dispatchers.IO) {
            if (settings.hasBackground) {
                imageStorage.loadBackgroundBitmap(maxEdgePx = PREVIEW_MAX_EDGE_PX)
            } else {
                null
            }
        }
    }

    LaunchedEffect(settings.hasCutout, settings.cutoutVersion) {
        cutoutBitmap = withContext(Dispatchers.IO) {
            if (settings.hasCutout) {
                imageStorage.loadCutoutBitmap(maxEdgePx = PREVIEW_MAX_EDGE_PX)
            } else {
                null
            }
        }
    }

    val blurRadius = DepthClockRenderer.blurRadiusForIntensity(settings.intensity, settings.effect)
    LaunchedEffect(bgBitmap, blurRadius, settings.effect.isGlassEffect) {
        if (!settings.effect.isGlassEffect) return@LaunchedEffect
        delay(35L)
        val source = bgBitmap
        blurredBackdrop = withContext(Dispatchers.Default) {
            if (source != null && !source.isRecycled) {
                FastBlur.createBlurredBackdrop(source, blurRadius)
            } else {
                DepthClockRenderer.createDefaultBlurredBackdrop(blurRadius)
            }
        }
    }

    val pickBackgroundLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    imageStorage.saveBackgroundFromUri(uri)
                }
                if (saved) {
                    settingsRepository.markBackgroundUpdated(true)
                } else {
                    Toast.makeText(context, "Could not load image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickCutoutLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    imageStorage.saveCutoutFromUri(uri)
                }
                if (saved) {
                    settingsRepository.markCutoutUpdated(true)
                } else {
                    Toast.makeText(context, "Could not load cutout", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val assets = remember(bgBitmap, blurredBackdrop, cutoutBitmap) {
        RenderAssets(
            background = bgBitmap,
            blurredBackdrop = blurredBackdrop,
            cutout = cutoutBitmap
        )
    }

    DepthClockEditorScreen(
        settings = settings,
        assets = assets,
        renderer = renderer,
        typefaces = typefaces,
        is24Hour = is24Hour,
        timeTickMillis = timeTickMillis,
        onPickBackground = {
            pickBackgroundLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onClearBackground = {
            scope.launch {
                withContext(Dispatchers.IO) { imageStorage.clearBackground() }
                settingsRepository.markBackgroundUpdated(false)
            }
        },
        onPickCutout = {
            pickCutoutLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onClearCutout = {
            scope.launch {
                withContext(Dispatchers.IO) { imageStorage.clearCutout() }
                settingsRepository.markCutoutUpdated(false)
            }
        },
        onDisplayModeSelected = settingsRepository::updateDisplayMode,
        onStyleSelected = settingsRepository::updateStyle,
        onLayoutSelected = settingsRepository::updateLayout,
        onEffectSelected = settingsRepository::updateEffect,
        onSizeChanged = settingsRepository::updateSizeFactor,
        onScaleYChanged = settingsRepository::updateScaleY,
        onScaleXChanged = settingsRepository::updateScaleX,
        onLetterSpacingChanged = settingsRepository::updateLetterSpacing,
        onYPositionChanged = settingsRepository::updateYPosition,
        onXOffsetChanged = settingsRepository::updateXOffset,
        onTiltChanged = settingsRepository::updateTiltDegrees,
        onResetShape = settingsRepository::resetShape,
        onIntensityChanged = settingsRepository::updateIntensity,
        onStrokeStrengthChanged = settingsRepository::updateStrokeStrength,
        onShadowDepthChanged = settingsRepository::updateShadowDepth,
        onColorSelected = settingsRepository::updateColor,
        onSecondaryColorSelected = settingsRepository::updateSecondaryColor,
        onApplyWallpaper = onApplyWallpaper
    )
}

private const val PREVIEW_MAX_EDGE_PX = 1280
