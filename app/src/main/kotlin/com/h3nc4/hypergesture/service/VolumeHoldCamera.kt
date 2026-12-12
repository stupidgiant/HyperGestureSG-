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

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast

/**
 * stupidgiant fork: on the lock screen, holding volume up opens the camera in video mode and
 * holding volume down opens it for a photo, whatever is playing.
 *
 * Only the two volume keys, and only while the keyguard is up and no call is ringing or running.
 * A short press is handed to [AudioManager] here so volume still works on the lock screen, one
 * step on release instead of on press. Every other key and every unlocked press passes through
 * untouched. Once in the camera, set its "Volume buttons function" to Shutter.
 */
class VolumeHoldCamera(
    private val context: Context,
    private val handler: Handler,
    private val onLaunched: () -> Unit = {},
) {

    private var pressedKey = 0
    private var fired = false

    private val launch = Runnable { fire() }

    /** True when the event was taken and must not reach the system. */
    fun onKeyEvent(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (key != KeyEvent.KEYCODE_VOLUME_UP && key != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onDown(key, event.repeatCount)
            KeyEvent.ACTION_UP -> onUp(key)
            else -> false
        }
    }

    fun cancel() {
        handler.removeCallbacks(launch)
        pressedKey = 0
    }

    private fun onDown(key: Int, repeat: Int): Boolean {
        if (pressedKey == key) return true // auto-repeat of the press we already took
        if (repeat > 0 || !shouldTake()) return false
        pressedKey = key
        fired = false
        handler.postDelayed(launch, HOLD_MS)
        return true
    }

    private fun onUp(key: Int): Boolean {
        if (pressedKey != key) return false
        handler.removeCallbacks(launch)
        pressedKey = 0
        if (!fired) {
            val direction = if (key == KeyEvent.KEYCODE_VOLUME_UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            runCatching {
                context.getSystemService(AudioManager::class.java)?.adjustSuggestedStreamVolume(
                    direction,
                    AudioManager.USE_DEFAULT_STREAM_TYPE,
                    AudioManager.FLAG_SHOW_UI,
                )
            }
        }
        return true
    }

    private fun shouldTake(): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true &&
            !InCall.active(context)

    private fun fire() {
        val video = pressedKey == KeyEvent.KEYCODE_VOLUME_UP
        fired = true
        runCatching {
            context.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        }
        wake()
        // Xiaomi's own lock screen starts its camera with these extras, which tell it to sit above
        // the keyguard; the stock camera packages are tried first, then whatever answers.
        val intents = buildList {
            val action = if (video) {
                MediaStore.INTENT_ACTION_VIDEO_CAMERA
            } else {
                MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
            }
            for (pkg in listOf("com.android.camera", null)) add(launchIntent(action, pkg))
            if (!video) add(launchIntent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, null))
        }
        for (intent in intents) {
            val started = runCatching { context.startActivity(intent) }
                .onFailure { Log.w(TAG, "VOLUME_HOLD_CAMERA ${intent.action} threw", it) }
                .isSuccess
            if (started) {
                Log.i(TAG, "VOLUME_HOLD_CAMERA ${if (video) "video" else "photo"} via ${intent.action}")
                runCatching(onLaunched)
                return
            }
        }
        runCatching { Toast.makeText(context, "Camera didn't open", Toast.LENGTH_SHORT).show() }
    }

    private fun launchIntent(action: String, pkg: String?) = Intent(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra("com.android.systemui.camera_launch_source", "lockscreen_affordance")
        .putExtra("ShowCameraWhenLocked", true)
        .putExtra("StartActivityWhenLocked", true)
        .apply { if (pkg != null) setPackage(pkg) }

    // The screen is usually off when the key is held; the camera activity needs it on to show.
    @Suppress("DEPRECATION")
    private fun wake() {
        runCatching {
            context.getSystemService(PowerManager::class.java)
                ?.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "hypergesture:volume-camera",
                )
                ?.acquire(WAKE_MS)
        }
    }

    private companion object {
        const val TAG = "HyperGesture"
        const val HOLD_MS = 450L
        const val WAKE_MS = 5_000L
    }
}
