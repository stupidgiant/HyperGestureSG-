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

/**
 * stupidgiant fork: a screenshot needs a swipe up along both side edges in one touch stream.
 * Each edge reports its half as it lifts; the second half completes the pair. A stream that
 * ends clears it, so two lone swipes a moment apart never add up to a screenshot.
 */
internal class ScreenshotPair {

    private val halves = mutableSetOf<ScreenEdge>()

    /** True when [edge] completes the pair, that is when both side edges have swiped up. */
    fun offer(edge: ScreenEdge): Boolean {
        if (edge == ScreenEdge.BOTTOM) return false
        halves.add(edge)
        return halves.size == 2
    }

    fun reset() {
        halves.clear()
    }
}
