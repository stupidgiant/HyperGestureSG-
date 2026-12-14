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


package com.h3nc4.hypergesture.gesture

import kotlin.math.abs

/**
 * stupidgiant fork: what the trail drawn for a swipe along a side edge should show, kept free
 * of Android so it can be tested. It appears once a stroke reads as vertical, grows towards
 * [EdgeTrail.ARM_DP], and widens with an arrow once the tracker commits to the stroke.
 */
class EdgeTrailState {

    enum class Phase { HIDDEN, FOLLOWING, ARMED, FIRED }

    var phase: Phase = Phase.HIDDEN
        private set

    /** 0 at the first sign of a vertical stroke, 1 where it arms. */
    var progress: Float = 0f
        private set

    /** True for a stroke heading up the screen. */
    var upward: Boolean = true
        private set

    val visible: Boolean get() = phase != Phase.HIDDEN

    fun follow(action: TrackerAction, verticalDp: Float, inwardDp: Float) {
        when (action) {
            is TrackerAction.Armed -> if (action.alongEdge != null) arm(verticalDp) else hide()
            is TrackerAction.Fire -> if (phase == Phase.ARMED && action.action.isAlongEdge) {
                phase = Phase.FIRED
                progress = 1f
            } else {
                hide()
            }
            is TrackerAction.Unused, is TrackerAction.Reverted, is TrackerAction.Disarmed -> hide()
            else -> if (phase != Phase.ARMED && phase != Phase.FIRED) lean(verticalDp, inwardDp)
        }
    }

    fun hide() {
        phase = Phase.HIDDEN
        progress = 0f
    }

    private fun arm(verticalDp: Float) {
        phase = Phase.ARMED
        progress = 1f
        upward = verticalDp < 0f
    }

    // Shown only while the stroke stays in the same cone the tracker arms in, so a Back swipe
    // never flashes it.
    private fun lean(verticalDp: Float, inwardDp: Float) {
        val along = abs(verticalDp)
        if (along < EdgeTrail.APPEAR_DP || abs(inwardDp) > along * EdgeTrail.TOLERANCE) {
            hide()
            return
        }
        phase = Phase.FOLLOWING
        upward = verticalDp < 0f
        progress = ((along - EdgeTrail.APPEAR_DP) / (EdgeTrail.ARM_DP - EdgeTrail.APPEAR_DP)).coerceIn(0f, 1f)
    }

    private val GestureAction.isAlongEdge: Boolean
        get() = this == GestureAction.Screenshot || this == GestureAction.PopOut
}

object EdgeTrail {
    /** Vertical travel before the trail shows at all. */
    const val APPEAR_DP = 12f

    /** Matches [GestureConfiguration.sideVerticalSwipeDistanceDp]'s default. */
    const val ARM_DP = 120f

    const val TOLERANCE = 0.35f

    /** Gap between the screen edge and the trail. */
    const val INSET_DP = 3f

    const val THIN_DP = 8f

    const val ARMED_DP = 22f

    const val ARROW_DP = 10f

    /** How far past the finger the armed trail reaches, so the thumb doesn't hide the arrow. */
    const val ARROW_AHEAD_DP = 44f

    const val OUTLINE_DP = 1.2f
}
