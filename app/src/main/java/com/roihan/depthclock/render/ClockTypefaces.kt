package com.roihan.depthclock.render

import android.content.Context
import android.graphics.Typeface
import com.roihan.depthclock.model.ClockStyle
import java.util.concurrent.ConcurrentHashMap

class ClockTypefaces(context: Context) {

    private val assets = context.applicationContext.assets
    private val cache = ConcurrentHashMap<ClockStyle, Typeface>()

    fun forStyle(style: ClockStyle): Typeface {
        return cache.getOrPut(style) {
            runCatching {
                Typeface.createFromAsset(assets, style.fontAsset)
            }.getOrElse {
                when (style) {
                    ClockStyle.MINIMAL -> Typeface.create("sans-serif-light", Typeface.NORMAL)
                    ClockStyle.TALL_MAGAZINE -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
                    ClockStyle.STACKED -> Typeface.create("sans-serif", Typeface.BOLD)
                    ClockStyle.INLINE -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                }
            }
        }
    }
}
