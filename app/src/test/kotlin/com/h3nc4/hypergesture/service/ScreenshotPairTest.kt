// Copyright (C) 2026  Henrique Almeida <me@h3nc4.com>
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

import com.h3nc4.hypergesture.gesture.ScreenEdge
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotPairTest {

    private val pair = ScreenshotPair()

    @Test
    fun `one side edge alone is not a screenshot`() {
        assertFalse(pair.offer(ScreenEdge.LEFT))
        assertFalse(pair.offer(ScreenEdge.LEFT))
    }

    @Test
    fun `both side edges complete the pair in either order`() {
        assertFalse(pair.offer(ScreenEdge.RIGHT))
        assertTrue(pair.offer(ScreenEdge.LEFT))
    }

    @Test
    fun `a reset forgets the first half`() {
        pair.offer(ScreenEdge.LEFT)
        pair.reset()
        assertFalse(pair.offer(ScreenEdge.RIGHT))
    }

    @Test
    fun `the bottom edge never counts`() {
        assertFalse(pair.offer(ScreenEdge.BOTTOM))
        assertFalse(pair.offer(ScreenEdge.LEFT))
    }

    @Test
    fun `the opposite side edge takes a finger at once only when pairing is on`() {
        val others = OtherEdges()
        others.hold(ScreenEdge.LEFT, nowMs = 0L)
        assertFalse(others.touchable(ScreenEdge.RIGHT, held = true))
        others.pairSides = true
        assertTrue(others.touchable(ScreenEdge.RIGHT, held = true))
        assertFalse(others.touchable(ScreenEdge.BOTTOM, held = true))
        assertFalse(others.touchable(ScreenEdge.LEFT, held = true))
    }
}
