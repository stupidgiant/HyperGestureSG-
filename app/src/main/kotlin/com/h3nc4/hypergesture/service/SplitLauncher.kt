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

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.widget.Toast

/**
 * stupidgiant fork: split screen on HyperOS, which refuses the accessibility split action
 * (AOSP's SystemUI stopped handling it in 12L and Xiaomi never took it back).
 *
 * Since 12L, FLAG_ACTIVITY_LAUNCH_ADJACENT lets a launch put a full-screen app into split
 * screen with the launched app beside it. So the app used before the one in front is
 * launched adjacent, pairing the two most recent apps. With no previous app, or if the launch
 * throws, Recents opens instead so split screen is one tap away.
 */
class SplitLauncher(private val service: AccessibilityService) {

    fun split(): Boolean {
        val global = runCatching {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        }.getOrDefault(false)
        if (global) {
            Log.i(TAG, "SPLIT via global action")
            return true
        }
        val recent = PopOutLauncher.recentPackages(service)
        val partner = recent.getOrNull(1)
        val intent = partner?.let { service.packageManager.getLaunchIntentForPackage(it) }
        if (intent != null) {
            intent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
            )
            val launched = runCatching { service.startActivity(intent) }
                .onFailure { Log.w(TAG, "adjacent launch of $partner threw", it) }
                .isSuccess
            if (launched) {
                Log.i(TAG, "SPLIT ${recent.first()} beside $partner via launch-adjacent")
                return true
            }
        }
        Log.w(TAG, "SPLIT fell back to Recents (front=${recent.firstOrNull()} partner=$partner)")
        runCatching {
            val why = if (!PopOutLauncher.hasUsageAccess(service)) {
                "Split needs usage access for HyperGesture SG"
            } else {
                "No previous app to pair, pick one in Recents"
            }
            Toast.makeText(service, why, Toast.LENGTH_LONG).show()
        }
        return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
    }

    private companion object {
        const val TAG = "HyperGesture"
    }
}
