// Copyright (C) 2026  Jorge Castellanos (stupidgiant)
//
// This file is part of HyperGesture.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.

package com.h3nc4.hypergesture.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.ceil

/**
 * stupidgiant fork: three faint bars along the bottom edge, one per zone. Swiping up from the
 * left one opens Recents, the middle one Home and the right one Back. A window of its own that
 * takes no touches, so the strip under it still sees every swipe.
 */
internal class ZoneBarsOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val geometry: ScreenGeometry,
) {

    private val view = BarsView(context, geometry.density)

    private var attached = false

    fun install() {
        view.dark = isNightMode()
        val params = WindowManager.LayoutParams(
            geometry.widthPx,
            ceil((BAR_HEIGHT_DP + 2 * OUTLINE_DP) * geometry.density).toInt() + (ABOVE_EDGE_DP * geometry.density).toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        runCatching {
            windowManager.addView(view, params)
            attached = true
        }.onFailure { Log.e(TAG, "Could not add zone bars", it) }
    }

    fun remove() {
        if (attached) runCatching { windowManager.removeViewImmediate(view) }
        attached = false
    }

    private fun isNightMode(): Boolean =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    @SuppressLint("ViewConstructor")
    private class BarsView(context: Context, private val density: Float) : View(context) {

        var dark = false

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = OUTLINE_DP * density
        }

        private val bounds = RectF()

        // Light bars with a dark ring on a dark theme and the reverse on a light one, faint
        // enough to be nearly invisible but readable over any app.
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val ink = if (dark) Color.WHITE else Color.BLACK
            val ring = if (dark) Color.BLACK else Color.WHITE
            fill.color = Color.argb(FILL_ALPHA, Color.red(ink), Color.green(ink), Color.blue(ink))
            outline.color = Color.argb(RING_ALPHA, Color.red(ring), Color.green(ring), Color.blue(ring))
            val zone = width / 3f
            val barWidth = zone * BAR_FRACTION
            val outlinePx = OUTLINE_DP * density
            val bottom = height - ABOVE_EDGE_DP * density - outlinePx
            val top = bottom - BAR_HEIGHT_DP * density
            for (i in 0 until 3) {
                val centre = zone * (i + 0.5f)
                bounds.set(centre - barWidth / 2f, top, centre + barWidth / 2f, bottom)
                val radius = bounds.height() / 2f
                canvas.drawRoundRect(bounds, radius, radius, outline)
                canvas.drawRoundRect(bounds, radius, radius, fill)
            }
        }
    }

    private companion object {
        const val TAG = "HyperGesture"
        const val BAR_HEIGHT_DP = 3f
        const val OUTLINE_DP = 0.5f
        const val ABOVE_EDGE_DP = 3f
        const val BAR_FRACTION = 0.5f
        const val FILL_ALPHA = 90
        const val RING_ALPHA = 45
    }
}
