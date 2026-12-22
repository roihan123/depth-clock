package com.roihan.depthclock.render

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import com.roihan.depthclock.model.ClockStyle
import java.util.concurrent.ConcurrentHashMap

class ClockTypefaces(context: Context) {

    private val assets = context.applicationContext.assets
    private val cache = ConcurrentHashMap<ClockStyle, Typeface>()
    private val composeCache = ConcurrentHashMap<ClockStyle, FontFamily>()

    fun forStyle(style: ClockStyle): Typeface {
        return cache.getOrPut(style) {
            runCatching {
                Typeface.createFromAsset(assets, style.fontAsset)
            }.getOrElse {
                when (style) {
                    ClockStyle.MINIMAL -> Typeface.create("sans-serif-light", Typeface.NORMAL)
                    ClockStyle.CONDENSED, ClockStyle.POSTER ->
                        Typeface.create("sans-serif-condensed", Typeface.BOLD)
                    ClockStyle.EDITORIAL -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    ClockStyle.MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    ClockStyle.GEOMETRIC, ClockStyle.SOFT ->
                        Typeface.create("sans-serif", Typeface.BOLD)
                    ClockStyle.MODERN -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                }
            }
        }
    }

    fun composeFamilyForStyle(style: ClockStyle): FontFamily {
        return composeCache.getOrPut(style) {
            FontFamily(forStyle(style))
        }
    }
}
