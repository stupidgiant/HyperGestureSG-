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

import android.content.Context
import android.media.AudioManager

/**
 * stupidgiant fork: whether a phone or app call (WhatsApp and the like set the communication
 * mode) is in progress or ringing, read from the audio mode, which needs no permission.
 */
object InCall {
    fun active(context: Context): Boolean = runCatching {
        val mode = context.getSystemService(AudioManager::class.java)?.mode ?: return false
        mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }.getOrDefault(false)
}
