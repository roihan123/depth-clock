package com.roihan.depthclock.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.service.wallpaper.WallpaperService
import android.text.format.DateFormat
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import com.roihan.depthclock.data.ImageStorage
import com.roihan.depthclock.data.SettingsRepository
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.render.ClockTypefaces
import com.roihan.depthclock.render.DepthClockRenderer
import com.roihan.depthclock.render.FastBlur
import com.roihan.depthclock.render.RenderAssets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Calendar

class DepthClockWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = DepthClockEngine()

    private inner class DepthClockEngine : Engine() {

        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val renderLock = Any()

        private lateinit var settingsRepository: SettingsRepository
        private lateinit var imageStorage: ImageStorage
        private lateinit var renderer: DepthClockRenderer
        private var keyguardManager: KeyguardManager? = null

        @Volatile
        private var currentSettings: ClockSettings = ClockSettings()

        @Volatile
        private var currentAssets: RenderAssets = RenderAssets()

        @Volatile
        private var isSurfaceReady: Boolean = false

        @Volatile
        private var isEngineVisible: Boolean = false

        @Volatile
        private var cachedBgVersion: Long = -1L

        @Volatile
        private var cachedCutoutVersion: Long = -1L

        @Volatile
        private var cachedBlurRadius: Int = -1

        @Volatile
        private var cachedBlurForCustomBg: Boolean = false

        @Volatile
        private var cachedWallpaperColors: WallpaperColors? = null

        private var assetLoadJob: Job? = null
        private var receiverRegistered: Boolean = false

        private val preferenceListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                currentSettings = settingsRepository.currentSettings()
                scheduleAssetsAndDraw()
            }

        private val systemReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_TIME_TICK,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_USER_PRESENT,
                    Intent.ACTION_SCREEN_ON -> {
                        if (isEngineVisible && isSurfaceReady) {
                            drawFrame()
                        }
                    }
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            settingsRepository = SettingsRepository(applicationContext)
            imageStorage = ImageStorage(applicationContext)
            renderer = DepthClockRenderer(ClockTypefaces(applicationContext))
            keyguardManager = applicationContext.getSystemService(KeyguardManager::class.java)

            currentSettings = settingsRepository.currentSettings()
            settingsRepository.registerExternalListener(preferenceListener)
            scheduleAssetsAndDraw(forceReload = true)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            isSurfaceReady = true
            if (isEngineVisible) {
                drawFrame()
            }
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            isSurfaceReady = width > 0 && height > 0
            if (isSurfaceReady && isEngineVisible) {
                drawFrame()
            }
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            if (isSurfaceReady) {
                drawFrame()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            isSurfaceReady = false
            unregisterSystemReceiver()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            isEngineVisible = visible
            if (visible) {
                registerSystemReceiver()
                currentSettings = settingsRepository.currentSettings()
                scheduleAssetsAndDraw()
            } else {
                unregisterSystemReceiver()
            }
        }

        override fun onComputeColors(): WallpaperColors? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
            return cachedWallpaperColors ?: defaultWallpaperColors()
        }

        override fun onDestroy() {
            unregisterSystemReceiver()
            if (::settingsRepository.isInitialized) {
                settingsRepository.unregisterExternalListener(preferenceListener)
                settingsRepository.release()
            }
            assetLoadJob?.cancel()
            engineScope.cancel()
            synchronized(renderLock) {
                currentAssets = RenderAssets()
            }
            super.onDestroy()
        }

        private fun scheduleAssetsAndDraw(forceReload: Boolean = false) {
            val target = currentSettings
            val targetBlurRadius = DepthClockRenderer.blurRadiusForIntensity(
                intensity = target.intensity,
                effect = target.effect
            )
            val bgChanged = forceReload || cachedBgVersion != target.backgroundVersion
            val cutoutChanged = forceReload || cachedCutoutVersion != target.cutoutVersion
            val blurNeeded = target.effect.isGlassEffect && (
                bgChanged ||
                    cachedBlurRadius != targetBlurRadius ||
                    cachedBlurForCustomBg != target.hasBackground ||
                    currentAssets.blurredBackdrop == null
                )

            if (!bgChanged && !cutoutChanged && !blurNeeded) {
                if (isEngineVisible && isSurfaceReady) {
                    drawFrame()
                }
                return
            }

            assetLoadJob?.cancel()
            assetLoadJob = engineScope.launch(Dispatchers.IO) {
                val previous = currentAssets

                val newBg: Bitmap? = if (bgChanged) {
                    if (target.hasBackground && imageStorage.hasBackgroundFile()) {
                        imageStorage.loadBackgroundBitmap()
                    } else {
                        null
                    }
                } else {
                    previous.background
                }

                val newCutout: Bitmap? = if (cutoutChanged) {
                    if (target.hasCutout && imageStorage.hasCutoutFile()) {
                        imageStorage.loadCutoutBitmap()
                    } else {
                        null
                    }
                } else {
                    previous.cutout
                }

                val newBlur: Bitmap? = if (target.effect.isGlassEffect) {
                    if (bgChanged ||
                        cachedBlurRadius != targetBlurRadius ||
                        cachedBlurForCustomBg != (newBg != null) ||
                        previous.blurredBackdrop == null
                    ) {
                        if (newBg != null) {
                            FastBlur.createBlurredBackdrop(newBg, targetBlurRadius)
                        } else {
                            DepthClockRenderer.createDefaultBlurredBackdrop(targetBlurRadius)
                        }
                    } else {
                        previous.blurredBackdrop
                    }
                } else {
                    previous.blurredBackdrop
                }

                synchronized(renderLock) {
                    currentAssets = RenderAssets(
                        background = newBg,
                        blurredBackdrop = newBlur,
                        cutout = newCutout
                    )
                    cachedBgVersion = target.backgroundVersion
                    cachedCutoutVersion = target.cutoutVersion
                    if (target.effect.isGlassEffect) {
                        cachedBlurRadius = targetBlurRadius
                        cachedBlurForCustomBg = newBg != null
                    }
                }

                if (bgChanged && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    updateWallpaperColors(newBg)
                }

                if (isEngineVisible && isSurfaceReady) {
                    drawFrame()
                }
            }
        }

        private fun drawFrame() {
            val holder = surfaceHolder ?: return
            if (!isSurfaceReady) return

            synchronized(renderLock) {
                val surface = holder.surface
                if (surface == null || !surface.isValid) return

                val isLocked = keyguardManager?.isKeyguardLocked == true
                // Always display the clock inside the system live-wallpaper preview chooser
                val showClock = isPreview || currentSettings.displayMode.shouldShowClock(isLocked)

                var canvas: Canvas? = null
                try {
                    canvas = lockOptimalCanvas(holder)
                    if (canvas != null) {
                        renderer.draw(
                            canvas = canvas,
                            width = canvas.width,
                            height = canvas.height,
                            settings = currentSettings,
                            assets = currentAssets,
                            is24Hour = DateFormat.is24HourFormat(applicationContext),
                            calendar = Calendar.getInstance(),
                            showClock = showClock
                        )
                    }
                } catch (_: IllegalArgumentException) {
                    // Surface may be torn down during rapid lock/unlock transitions (e.g., HyperOS).
                } catch (_: IllegalStateException) {
                    // Surface temporarily unavailable; next surface callback will redraw cleanly.
                } finally {
                    if (canvas != null) {
                        runCatching { holder.unlockCanvasAndPost(canvas) }
                    }
                }
            }
        }

        private fun lockOptimalCanvas(holder: SurfaceHolder): Canvas? {
            return try {
                holder.lockHardwareCanvas()
            } catch (_: Exception) {
                runCatching { holder.lockCanvas() }.getOrNull()
            }
        }

        private fun registerSystemReceiver() {
            if (receiverRegistered) return
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                applicationContext.registerReceiver(
                    systemReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                applicationContext.registerReceiver(systemReceiver, filter)
            }
            receiverRegistered = true
        }

        private fun unregisterSystemReceiver() {
            if (!receiverRegistered) return
            runCatching { applicationContext.unregisterReceiver(systemReceiver) }
            receiverRegistered = false
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        private fun updateWallpaperColors(background: Bitmap?) {
            cachedWallpaperColors = if (background != null && !background.isRecycled) {
                runCatching { WallpaperColors.fromBitmap(background) }
                    .getOrElse { defaultWallpaperColors() }
            } else {
                defaultWallpaperColors()
            }
            runCatching { notifyColorsChanged() }
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        private fun defaultWallpaperColors(): WallpaperColors {
            return WallpaperColors(
                Color.valueOf(0xFF15294F.toInt()),
                Color.valueOf(0xFF1D3B6E.toInt()),
                Color.valueOf(0xFF0A101F.toInt())
            )
        }
    }
}
