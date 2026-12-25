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

package com.h3nc4.hypergesture.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.h3nc4.hypergesture.R
import com.h3nc4.hypergesture.gesture.GestureAction
import com.h3nc4.hypergesture.navigation.NavigationIntegrationFactory
import kotlinx.coroutines.CoroutineScope

/**
 * MIUI/HyperOS occasionally returns `false` from
 * [AccessibilityService.performGlobalAction] for no clear reason, so failures are
 * recorded for the diagnostics panel instead of looking like a recognizer bug.
 */
class GestureActionPerformer(private val service: AccessibilityService, scope: CoroutineScope) {

    private val switcher = AppSwitcher(service, scope)

    private val popOut = PopOutLauncher(service)

    private val split = SplitLauncher(service)

    private val assistantTag: String? by lazy {
        NavigationIntegrationFactory.create(service).assistantAttributionTag
    }

    /** Starts reading the app order for [stream] once it arms as a switch. */
    fun prepareAppSwitch(stream: Long) = switcher.prepare(stream)

    // stupidgiant fork: the system-heavy actions (split, screenshot, floating window) can stack up
    // when a scroll near the edge reads as several swipes in a row, and HyperOS's SystemUI can fall
    // over under a burst of them. One every COOLDOWN_MS is plenty for a person.
    private var lastHeavyAt = 0L

    fun perform(action: GestureAction, stream: Long): Boolean {
        // stupidgiant fork: holding the phone to the ear or in a hand during a call puts a palm on
        // the edge strips, which read as swipes. Back and Home stay; everything else waits.
        if (action !in CALL_SAFE_ACTIONS && InCall.active(service)) {
            Log.w(TAG, "${action.id} skipped: a call is in progress")
            return false
        }
        if (action == GestureAction.Screenshot || action == GestureAction.SplitScreen || action == GestureAction.PopOut) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastHeavyAt < HEAVY_COOLDOWN_MS) {
                Log.w(TAG, "${action.id} skipped: another split/screenshot/pop-out ran ${now - lastHeavyAt} ms ago")
                return false
            }
            lastHeavyAt = now
        }
        if (action == GestureAction.Recents && openLauncherRecents()) return true
        val globalAction = when (action) {
            GestureAction.Back -> AccessibilityService.GLOBAL_ACTION_BACK
            GestureAction.Home -> AccessibilityService.GLOBAL_ACTION_HOME
            GestureAction.Recents -> AccessibilityService.GLOBAL_ACTION_RECENTS
            GestureAction.Screenshot -> AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            GestureAction.SplitScreen -> return split.split()
            GestureAction.PopOut -> return popOut.popOut()
            // Android exposes no global action for these, so they launch instead.
            GestureAction.PreviousApp -> return switcher.step(toPrevious = true, stream)
            GestureAction.NextApp -> return switcher.step(toPrevious = false, stream)
            GestureAction.CircleToSearch -> return circleToSearch()
        }

        // performGlobalAction throws instead of returning false once the service has been
        // unbound; uncaught that kills the process and flags the service "malfunctioning".
        val performed = runCatching { service.performGlobalAction(globalAction) }
            .getOrElse { throwable ->
                lastFailure = "${action.id}: performGlobalAction threw ${throwable.javaClass.name}"
                Log.w(TAG, "performGlobalAction(${action.id}) threw", throwable)
                return false
            }
        if (!performed) {
            // No retry: a repeated global action can double-navigate.
            lastFailure = "${action.id}: performGlobalAction returned false"
            Log.w(TAG, "performGlobalAction(${action.id}) returned false")
            // stupidgiant fork: say so on screen, since a refused split or screenshot is otherwise silent.
            if (action == GestureAction.Screenshot) {
                runCatching {
                    Toast.makeText(service, "HyperOS refused ${action.id}", Toast.LENGTH_SHORT).show()
                }
            }
        }
        return performed
    }

    // stupidgiant fork: SG Launcher has a recent apps screen of its own. Without it (or on a version
    // that lacks the screen) nothing matches the intent and the system's Recents opens as before.
    private fun openLauncherRecents(): Boolean = runCatching {
        service.startActivity(
            Intent(SG_RECENTS).setPackage(SG_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
        )
    }.isSuccess

    // A missing default assistant is invisible from a gesture, so it is said on screen too.
    private fun circleToSearch(): Boolean {
        val problem = CircleToSearchLauncher.launch(service, assistantTag) ?: return true
        lastCircleToSearchFailure = problem
        Log.w(TAG, "CIRCLE_TO_SEARCH_FAILED $problem")
        runCatching {
            Toast.makeText(service, R.string.toast_circle_to_search_failed, Toast.LENGTH_LONG)
                .show()
        }
        return false
    }

    companion object {
        private const val SG_LAUNCHER = "app.stupidgiant.launcher"
        private const val SG_RECENTS = "app.stupidgiant.launcher.RECENTS"

        private const val HEAVY_COOLDOWN_MS = 1500L

        private val CALL_SAFE_ACTIONS = setOf(GestureAction.Back, GestureAction.Home)

        private const val TAG = "HyperGesture"

        @Volatile
        var lastCircleToSearchFailure: String? = null
            private set

        @Volatile
        var lastFailure: String? = null
            private set
    }
}
