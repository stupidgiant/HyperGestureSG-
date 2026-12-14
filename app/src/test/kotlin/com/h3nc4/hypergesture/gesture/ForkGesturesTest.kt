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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stupidgiant fork's gestures, at the fork's defaults. 120dp = 330px, 40dp = 110px. */
class ForkGesturesTest {

    private val density = 2.75f

    private fun tracker(edge: ScreenEdge) = GestureTracker(edge, GestureConfiguration(), density)

    private fun sample(x: Float, y: Float, t: Long) = TouchSample(x, y, t)

    @Test
    fun `a swipe up along the left edge takes a screenshot on release`() {
        val t = tracker(ScreenEdge.LEFT)
        t.onDown(sample(5f, 1500f, 0L))
        val armed = t.onMove(sample(20f, 1100f, 80L))
        assertEquals(TrackerAction.Armed(scheduleHoldMs = null, alongEdge = GestureAction.Screenshot), armed)
        // Drifting inward afterwards does not turn it into Back.
        assertEquals(TrackerAction.None, t.onMove(sample(200f, 1050f, 120L)))
        assertEquals(
            TrackerAction.Fire(GestureAction.Screenshot, ScreenEdge.LEFT),
            t.onUp(sample(200f, 1050f, 150L)),
        )
    }

    @Test
    fun `a swipe down along the right edge pops the app out`() {
        val t = GestureTracker(ScreenEdge.RIGHT, GestureConfiguration(popOutSwipeEnabled = true), density)
        t.onDown(sample(1075f, 900f, 0L))
        t.onMove(sample(1065f, 1300f, 80L))
        assertEquals(
            TrackerAction.Fire(GestureAction.PopOut, ScreenEdge.RIGHT),
            t.onUp(sample(1065f, 1300f, 100L)),
        )
    }

    @Test
    fun `pop-out is off by default, so a swipe down along the edge goes to the app`() {
        val t = tracker(ScreenEdge.RIGHT)
        t.onDown(sample(1075f, 900f, 0L))
        t.onMove(sample(1065f, 1300f, 80L))
        assertTrue(t.onUp(sample(1065f, 1300f, 100L)) !is TrackerAction.Fire)
    }

    @Test
    fun `a short swipe up along the edge is spared for the app`() {
        val t = tracker(ScreenEdge.LEFT)
        t.onDown(sample(5f, 1500f, 0L))
        t.onMove(sample(5f, 1420f, 80L))
        assertTrue(t.onUp(sample(5f, 1420f, 100L)) is TrackerAction.Unused)
    }

    @Test
    fun `an inward swipe is still Back`() {
        val t = tracker(ScreenEdge.LEFT)
        t.onDown(sample(5f, 1500f, 0L))
        assertEquals(TrackerAction.Armed(scheduleHoldMs = null), t.onMove(sample(150f, 1440f, 80L)))
        assertEquals(TrackerAction.Fire(GestureAction.Back, ScreenEdge.LEFT), t.onUp(sample(150f, 1440f, 100L)))
    }

    @Test
    fun `a batched down and up along the edge still takes the screenshot`() {
        val t = tracker(ScreenEdge.RIGHT)
        t.onDown(sample(1075f, 1500f, 0L))
        assertEquals(
            TrackerAction.Fire(GestureAction.Screenshot, ScreenEdge.RIGHT),
            t.onUp(sample(1070f, 1100f, 90L)),
        )
    }

    @Test
    fun `swipe up and hold then let go splits the screen`() {
        val t = tracker(ScreenEdge.BOTTOM)
        t.onDown(sample(540f, 2395f, 0L))
        t.onMove(sample(540f, 2295f, 50L))
        assertEquals(TrackerAction.HoldReached, t.onHoldElapsed())
        assertEquals(TrackerAction.None, t.onMove(sample(545f, 2280f, 300L)))
        assertEquals(
            TrackerAction.Fire(GestureAction.SplitScreen, ScreenEdge.BOTTOM),
            t.onUp(sample(545f, 2280f, 400L)),
        )
    }

    @Test
    fun `swipe up, hold, then up again opens Recents and the release does nothing more`() {
        val t = tracker(ScreenEdge.BOTTOM)
        t.onDown(sample(540f, 2395f, 0L))
        t.onMove(sample(540f, 2295f, 50L))
        t.onHoldElapsed()
        assertEquals(TrackerAction.None, t.onMove(sample(540f, 2230f, 300L)))
        assertEquals(
            TrackerAction.Fire(GestureAction.Recents, ScreenEdge.BOTTOM),
            t.onMove(sample(540f, 2170f, 350L)),
        )
        assertEquals(TrackerAction.None, t.onUp(sample(540f, 2100f, 400L)))
    }

    @Test
    fun `holding then dragging back to the edge cancels the split`() {
        val t = tracker(ScreenEdge.BOTTOM)
        t.onDown(sample(540f, 2395f, 0L))
        t.onMove(sample(540f, 2295f, 50L))
        t.onHoldElapsed()
        t.onMove(sample(540f, 2390f, 300L))
        assertEquals(TrackerAction.Reverted, t.onUp(sample(540f, 2392f, 350L)))
    }

    @Test
    fun `a quick swipe up is still Home`() {
        val t = tracker(ScreenEdge.BOTTOM)
        t.onDown(sample(540f, 2395f, 0L))
        t.onMove(sample(540f, 2295f, 50L))
        assertEquals(TrackerAction.Fire(GestureAction.Home, ScreenEdge.BOTTOM), t.onUp(sample(540f, 2200f, 80L)))
    }

    @Test
    fun `the hold buzzes, and the split it leads to buzzes again on release`() {
        val gate = HapticGate()
        assertTrue(!gate.shouldTick(TrackerAction.Armed(scheduleHoldMs = 100L)))
        assertTrue(gate.shouldTick(TrackerAction.HoldReached))
        assertTrue(gate.shouldTick(TrackerAction.Fire(GestureAction.SplitScreen, ScreenEdge.BOTTOM)))
    }

    @Test
    fun `no Back bulge for a swipe along the edge`() {
        val belly = BackBellyState()
        belly.follow(TrackerAction.Armed(scheduleHoldMs = null, alongEdge = GestureAction.Screenshot), 5f)
        assertTrue(!belly.visible)
    }

    @Test
    fun `the split hold waits longer than the upstream Recents hold`() {
        val t = tracker(ScreenEdge.BOTTOM)
        t.onDown(sample(540f, 2395f, 0L))
        assertEquals(TrackerAction.Armed(scheduleHoldMs = 350L), t.onMove(sample(540f, 2295f, 50L)))
    }

    private fun pill() = GestureTracker(ScreenEdge.BOTTOM, GestureConfiguration(), density, handleCenterXPx = 540f)

    @Test
    fun `hold on the left half of the pill opens Recents straight away`() {
        val t = pill()
        t.onDown(sample(300f, 2395f, 0L))
        assertEquals(TrackerAction.Armed(scheduleHoldMs = 100L), t.onMove(sample(300f, 2295f, 50L)))
        assertEquals(TrackerAction.Fire(GestureAction.Recents, ScreenEdge.BOTTOM), t.onHoldElapsed())
        assertEquals(TrackerAction.None, t.onUp(sample(300f, 2295f, 400L)))
    }

    @Test
    fun `hold on the right half of the pill splits the screen`() {
        val t = pill()
        t.onDown(sample(800f, 2395f, 0L))
        assertEquals(TrackerAction.Armed(scheduleHoldMs = 350L), t.onMove(sample(800f, 2295f, 50L)))
        assertEquals(TrackerAction.HoldReached, t.onHoldElapsed())
        assertEquals(TrackerAction.Fire(GestureAction.SplitScreen, ScreenEdge.BOTTOM), t.onUp(sample(800f, 2290f, 500L)))
    }

    @Test
    fun `the trail shows for a vertical stroke, arms, and fires`() {
        val trail = EdgeTrailState()
        trail.follow(TrackerAction.None, -8f, 1f)
        assertTrue(!trail.visible)
        trail.follow(TrackerAction.None, -60f, 3f)
        assertEquals(EdgeTrailState.Phase.FOLLOWING, trail.phase)
        assertEquals(0.5f, trail.progress, 0.01f)
        assertTrue(trail.upward)
        trail.follow(TrackerAction.Armed(scheduleHoldMs = null, alongEdge = GestureAction.Screenshot), -120f, 3f)
        assertEquals(EdgeTrailState.Phase.ARMED, trail.phase)
        trail.follow(TrackerAction.None, -150f, 60f)
        assertEquals(EdgeTrailState.Phase.ARMED, trail.phase)
        trail.follow(TrackerAction.Fire(GestureAction.Screenshot, ScreenEdge.LEFT), -150f, 60f)
        assertEquals(EdgeTrailState.Phase.FIRED, trail.phase)
    }

    @Test
    fun `the trail never shows for a Back swipe`() {
        val trail = EdgeTrailState()
        trail.follow(TrackerAction.None, 14f, 20f)
        assertTrue(!trail.visible)
        trail.follow(TrackerAction.Armed(scheduleHoldMs = null), 14f, 70f)
        assertTrue(!trail.visible)
    }
}
