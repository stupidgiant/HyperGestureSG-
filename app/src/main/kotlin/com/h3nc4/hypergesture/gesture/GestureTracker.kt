// Copyright (C) 2026  Henrique Almeida <me@h3nc4.com>
// Copyright (C) 2026  Victor Eduardo (@victoresidoro)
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
 * Tracks one finger on one screen edge. Contains no Android types on purpose: that is the
 * whole reason gesture recognition can be tested on a plain JVM.
 *
 * [GestureConfiguration.maximumArmDurationMs] gates only the pre-arm phase; once armed a
 * gesture may be held indefinitely, or swipe-and-hold for Recents would be discarded.
 *
 * Recents fires mid-gesture, the moment the hold elapses: deciding on release instead
 * makes a merely slow Home swipe register as Recents, with no feedback about which.
 *
 * There is deliberately no minimum-velocity threshold, which would penalise the slow,
 * deliberate swipes a careful user makes.
 */
class GestureTracker(
    private val edge: ScreenEdge,
    private val configuration: GestureConfiguration,
    private val density: Float,
    /** Display x of the handle's centre, where a long press counts, or null for the whole edge. */
    private val handleCenterXPx: Float? = null,
    /**
     * stupidgiant fork: the display width when the bottom edge is split into three zones, or null
     * for upstream's single Home swipe. Up from the left third is Recents, the middle is Home
     * and the right third is Back.
     */
    private val zonesWidthPx: Float? = null,
) {

    // What an armed gesture became, as one field. A boolean beside a nullable also described a
    // fired hold that was sideways, and the checks against that state were unreachable.
    private sealed interface Arm {
        /** Armed for [shortAction], carrying the sample the hold's stillness is measured from. */
        data class Holding(val anchor: TouchSample) : Arm

        /** The hold already fired mid-gesture, so the release does nothing. */
        data object Fired : Arm

        /** A sideways swipe, which fires on release and schedules no hold. */
        data class Sideways(val action: GestureAction) : Arm

        /** A side swipe pulled back inside the trigger, which re-arms if pushed out again. */
        data object Retracted : Arm

        /** A swipe along a side edge, which fires [action] on release. */
        data class AlongEdge(val action: GestureAction) : Arm

        /** The bottom hold elapsed. Release splits, more upward travel from [anchor] opens Recents. */
        data class HeldForSplit(val anchor: TouchSample) : Arm
    }

    // The DOWN sample, kept after tracking ends so a release can still be explained: the arm
    // timeout stops the gesture and the UP behind it still reports a rejection reason.
    private var start: TouchSample? = null

    // The same sample while the gesture is live, and null when nothing is tracked. One field
    // rather than a boolean next to a nullable, which could disagree with it.
    private var tracked: TouchSample? = null

    // Null until the gesture arms.
    private var arm: Arm? = null

    // A still touch that may yet become a long press. Once the finger strays it stays cleared,
    // and a slow swipe that pauses later cannot start one.
    private var longPressPending = false

    private val shortAction: GestureAction
        get() = when {
            edge != ScreenEdge.BOTTOM -> GestureAction.Back
            else -> zoneAction()
        }

    // stupidgiant fork: judged by where the finger went down, so a swipe that drifts sideways
    // keeps the zone it began in.
    private fun zoneAction(): GestureAction {
        val width = zonesWidthPx ?: return GestureAction.Home
        val x = (start ?: return GestureAction.Home).xPx
        return when {
            x < width / 3f -> GestureAction.Recents
            x > width * 2f / 3f -> GestureAction.Back
            else -> GestureAction.Home
        }
    }

    private val holdAction: GestureAction? =
        if (edge == ScreenEdge.BOTTOM) GestureAction.Recents else null

    private val longPressAction: GestureAction? =
        if (edge == ScreenEdge.BOTTOM && configuration.circleToSearchEnabled) {
            GestureAction.CircleToSearch
        } else {
            null
        }

    private val holdMs: Long
        get() = if (holdSplits()) configuration.splitHoldMs else configuration.recentsHoldMs

    // stupidgiant fork: whether this swipe's hold leads to split screen rather than Recents.
    private fun holdSplits(): Boolean {
        if (!configuration.splitOnHoldEnabled) return false
        if (!configuration.splitOnRightHalfOnly) return true
        val center = handleCenterXPx ?: return true
        val down = start ?: return true
        return down.xPx >= center
    }

    private val minimumDistancePx: Float
        get() = density * when (edge) {
            ScreenEdge.BOTTOM -> configuration.bottomMinimumSwipeDistanceDp
            ScreenEdge.LEFT, ScreenEdge.RIGHT -> configuration.sideMinimumSwipeDistanceDp
        }

    private val stillnessPx: Float get() = configuration.holdStillnessDp * density

    private val longPressSlopPx: Float get() = configuration.platform.touchSlopDp * density

    private val handleHalfWidthPx: Float
        get() = density / 2f * maxOf(
            configuration.platform.handleWidthDp,
            PlatformDefaults.MIN_TOUCH_TARGET_DP,
        )

    fun onDown(sample: TouchSample): TrackerAction {
        start = sample
        tracked = sample
        arm = null
        longPressPending = longPressAction != null && overHandle(sample)
        return if (longPressPending) {
            TrackerAction.ScheduleLongPress(configuration.effectiveCircleToSearchHoldMs)
        } else {
            TrackerAction.None
        }
    }

    fun onMove(sample: TouchSample): TrackerAction {
        val origin = tracked ?: return TrackerAction.None
        if (longPressPending && strayedBeyondSlop(origin, sample)) longPressPending = false
        val state = arm
        return if (state == null) whileArming(origin, sample) else whileArmed(origin, state, sample)
    }

    private fun whileArming(origin: TouchSample, sample: TouchSample): TrackerAction {
        // A pending long press holds the arm window open, or a system touch and hold delay
        // of 1000 or 1500 ms would be cut off by it and never fire.
        if (!longPressPending &&
            sample.timestampMs - origin.timestampMs > configuration.maximumArmDurationMs
        ) {
            tracked = null
            return TrackerAction.Unused(RejectionReason.TOO_SLOW_TO_ARM)
        }
        sidewaysAction(origin, sample)?.let { return armSideways(it) }
        alongEdgeAction(origin, sample)?.let {
            arm = Arm.AlongEdge(it)
            return TrackerAction.Armed(scheduleHoldMs = null, alongEdge = it)
        }
        if (!hasArmed(origin, sample)) return TrackerAction.None

        arm = Arm.Holding(sample)
        return TrackerAction.Armed(
            scheduleHoldMs = if (holdAction != null) holdMs else null,
        )
    }

    private fun whileArmed(origin: TouchSample, state: Arm, sample: TouchSample): TrackerAction {
        // Committed once armed: nothing later in the swipe changes what the release does.
        if (state is Arm.AlongEdge) return TrackerAction.None
        if (holdAction == null) return followSide(origin, state, sample)
        return when (state) {
            is Arm.HeldForSplit -> afterHold(state.anchor, sample)
            is Arm.Holding -> {
                // An upward drift can arm Home before the sideways travel accumulates, so a
                // gesture may still become a sideways one until the hold fires.
                sidewaysAction(origin, sample)?.let { return armSideways(it) }
                reanchorHold(state.anchor, sample)
            }
            is Arm.Sideways -> leaveSideways(origin, sample)
            // A fired hold leaves nothing for later samples to decide.
            else -> TrackerAction.None
        }
    }

    // A sideways drift can arm before the upward travel builds. A finger that then leaves the
    // sideways cone and meets the Home rule becomes Home, with a fresh hold for Recents.
    private fun leaveSideways(origin: TouchSample, sample: TouchSample): TrackerAction {
        if (sidewaysAction(origin, sample) != null || !hasArmed(origin, sample)) {
            return TrackerAction.None
        }
        arm = Arm.Holding(sample)
        return TrackerAction.RearmHold(holdMs)
    }

    // A back swipe is judged by where the finger is, against the same distance that armed it,
    // so pulling back inside the trigger disarms it and pushing out again re-arms it.
    private fun followSide(origin: TouchSample, state: Arm, sample: TouchSample): TrackerAction {
        val retracted = state is Arm.Retracted
        val past = isPastTrigger(origin, sample)
        if (retracted && past) {
            arm = Arm.Holding(sample)
            return TrackerAction.Armed(scheduleHoldMs = null)
        }
        if (!retracted && !past) {
            arm = Arm.Retracted
            return TrackerAction.Disarmed
        }
        return TrackerAction.None
    }

    private fun armSideways(action: GestureAction): TrackerAction {
        arm = Arm.Sideways(action)
        return TrackerAction.Armed(scheduleHoldMs = null, appSwitch = action)
    }

    // The hold may come anywhere along the swipe, so movement re-anchors, not cancels.
    private fun reanchorHold(reference: TouchSample, sample: TouchSample): TrackerAction {
        val moved = abs(sample.xPx - reference.xPx) > stillnessPx ||
            abs(sample.yPx - reference.yPx) > stillnessPx
        if (!moved) return TrackerAction.None

        arm = Arm.Holding(sample)
        return TrackerAction.RearmHold(holdMs)
    }

    fun onHoldElapsed(): TrackerAction {
        val action = holdAction ?: return TrackerAction.None
        val state = arm
        if (tracked == null || state !is Arm.Holding) return TrackerAction.None
        if (holdSplits()) {
            arm = Arm.HeldForSplit(state.anchor)
            return TrackerAction.HoldReached
        }
        arm = Arm.Fired
        return TrackerAction.Fire(action, edge)
    }

    // After the hold, a second push upward opens Recents mid-gesture; otherwise the release splits.
    private fun afterHold(anchor: TouchSample, sample: TouchSample): TrackerAction {
        val risenPx = anchor.yPx - sample.yPx
        if (risenPx < configuration.recentsAfterHoldDistanceDp * density) return TrackerAction.None
        arm = Arm.Fired
        return TrackerAction.Fire(GestureAction.Recents, edge)
    }

    /** Fires only for a touch still down, unarmed and within the slop since DOWN. */
    fun onLongPressElapsed(): TrackerAction {
        val action = longPressAction ?: return TrackerAction.None
        if (!longPressPending || arm != null) return TrackerAction.None
        longPressPending = false
        // Marked fired, so the release is consumed rather than read as Home or replayed.
        arm = Arm.Fired
        return TrackerAction.Fire(action, edge)
    }

    fun onUp(sample: TouchSample): TrackerAction {
        val origin = tracked
        val state = arm
        tracked = null
        longPressPending = false

        if (state is Arm.Fired) return TrackerAction.None
        if (origin == null) return TrackerAction.Unused(rejectionFor(start, sample))
        if (state is Arm.AlongEdge) return TrackerAction.Fire(state.action, edge)
        if (state is Arm.HeldForSplit) {
            // Dragged back down to the edge before letting go reads as changing one's mind.
            return if (isPastTrigger(origin, sample)) {
                TrackerAction.Fire(GestureAction.SplitScreen, edge)
            } else {
                TrackerAction.Reverted
            }
        }
        if (state != null) {
            // The release point decides, so a swipe brought back to the edge in one batched
            // event reverts as surely as one that disarmed on the way.
            if (holdAction == null && !isPastTrigger(origin, sample)) return TrackerAction.Reverted
            return TrackerAction.Fire((state as? Arm.Sideways)?.action ?: shortAction, edge)
        }

        // A stream can arrive as DOWN then UP with no MOVE between - event batching under
        // load does this, and a slow emulator does it reliably. The release is still a
        // swipe if it clears the threshold on its own, so judge it by the same rule.
        if (sample.timestampMs - origin.timestampMs <= configuration.maximumArmDurationMs) {
            val late = sidewaysAction(origin, sample) ?: alongEdgeAction(origin, sample)
            if (late != null) return TrackerAction.Fire(late, edge)
            if (hasArmed(origin, sample)) return TrackerAction.Fire(shortAction, edge)
        }
        return TrackerAction.Unused(rejectionFor(origin, sample))
    }

    fun onCancel() {
        start = null
        tracked = null
        arm = null
        longPressPending = false
    }

    // Launcher3 aborts a handle long press past the platform touch slop, as a distance.
    private fun strayedBeyondSlop(reference: TouchSample, sample: TouchSample): Boolean {
        val dx = sample.xPx - reference.xPx
        val dy = sample.yPx - reference.yPx
        return dx * dx + dy * dy > longPressSlopPx * longPressSlopPx
    }

    private fun overHandle(sample: TouchSample): Boolean {
        val center = handleCenterXPx ?: return true
        return abs(sample.xPx - center) <= handleHalfWidthPx
    }

    // A swipe along the bottom edge rather than up from it. Only the bottom edge offers this:
    // on a side edge the sideways axis is the one that already means Back.
    private fun sidewaysAction(origin: TouchSample, sample: TouchSample): GestureAction? {
        if (edge != ScreenEdge.BOTTOM) return null
        // stupidgiant fork: with the three zones, a sideways stroke from the middle zone cycles
        // apps whatever the upstream switch says, and the outer zones never do.
        if (zonesWidthPx != null) {
            if (zoneAction() != GestureAction.Home) return null
        } else if (!configuration.appSwitchEnabled) {
            return null
        }
        val sideways = sample.xPx - origin.xPx
        if (abs(sideways) < minimumDistancePx) return null
        // Held to the same cone as every other gesture, measured the other way round.
        if (abs(sample.yPx - origin.yPx) > abs(sideways) * configuration.offAxisToleranceRatio) {
            return null
        }
        return if (sideways > 0f) GestureAction.PreviousApp else GestureAction.NextApp
    }

    // stupidgiant fork: a stroke up or down along a side edge, rather than in from it. Held to a
    // narrower cone than Back, so a diagonal swipe in from the edge stays Back.
    private fun alongEdgeAction(origin: TouchSample, sample: TouchSample): GestureAction? {
        if (edge == ScreenEdge.BOTTOM) return null
        val vertical = sample.yPx - origin.yPx
        if (abs(vertical) < configuration.sideVerticalSwipeDistanceDp * density) return null
        if (abs(sample.xPx - origin.xPx) > abs(vertical) * ALONG_EDGE_TOLERANCE) return null
        return when {
            vertical < 0f && configuration.screenshotSwipeEnabled -> GestureAction.Screenshot
            vertical > 0f && configuration.popOutSwipeEnabled -> GestureAction.PopOut
            else -> null
        }
    }

    private fun hasArmed(origin: TouchSample, sample: TouchSample): Boolean {
        val travelPx = travelFrom(origin, sample)
        if (travelPx < minimumDistancePx) return false
        val offAxisPx = offAxisFrom(origin, sample)
        return abs(offAxisPx) <= travelPx * configuration.offAxisToleranceRatio
    }

    private fun isPastTrigger(origin: TouchSample, sample: TouchSample): Boolean =
        travelFrom(origin, sample) >= minimumDistancePx

    /** Positive inward, negative outward. */
    private fun travelFrom(origin: TouchSample, sample: TouchSample): Float = when (edge) {
        ScreenEdge.LEFT -> sample.xPx - origin.xPx
        ScreenEdge.RIGHT -> origin.xPx - sample.xPx
        ScreenEdge.BOTTOM -> origin.yPx - sample.yPx
    }

    private fun offAxisFrom(origin: TouchSample, sample: TouchSample): Float = when (edge) {
        ScreenEdge.LEFT, ScreenEdge.RIGHT -> sample.yPx - origin.yPx
        ScreenEdge.BOTTOM -> sample.xPx - origin.xPx
    }

    private fun rejectionFor(origin: TouchSample?, sample: TouchSample): RejectionReason {
        if (origin == null) return RejectionReason.NO_MOVEMENT
        val travelPx = travelFrom(origin, sample)
        val offAxisPx = abs(offAxisFrom(origin, sample))
        val movedAtAll = abs(travelPx) > 0f || offAxisPx > 0f
        return when {
            !movedAtAll -> RejectionReason.NO_MOVEMENT
            travelPx < 0f -> RejectionReason.WRONG_DIRECTION
            travelPx < minimumDistancePx -> RejectionReason.INSUFFICIENT_MOVEMENT
            offAxisPx > travelPx * configuration.offAxisToleranceRatio -> RejectionReason.OFF_AXIS
            sample.timestampMs - origin.timestampMs > configuration.maximumArmDurationMs ->
                RejectionReason.TOO_SLOW_TO_ARM
            else -> RejectionReason.INSUFFICIENT_MOVEMENT
        }
    }

    private companion object {
        /** Sideways drift allowed per unit of travel along the edge, about 27 degrees. */
        const val ALONG_EDGE_TOLERANCE = 0.35f
    }
}
