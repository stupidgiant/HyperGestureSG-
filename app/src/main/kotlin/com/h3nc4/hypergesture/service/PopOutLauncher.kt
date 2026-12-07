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

import android.app.ActivityOptions
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Toast

/**
 * stupidgiant fork, experimental: reopens the app in front as a HyperOS floating window.
 *
 * Android gives accessibility services no global action for this, so the app in front is read
 * from usage events (the same usage access app switching needs) and relaunched with launch
 * options that ask for a floating window. HyperOS's own helper is tried first, then the AOSP
 * freeform windowing mode. Either may be refused by the system, which then opens the app
 * full screen, or not at all: the toast and [lastFailure] say which.
 */
class PopOutLauncher(private val context: Context) {

    fun popOut(): Boolean {
        val packageName = frontPackage() ?: return fail(
            "pop-out: no app in front found, usage access is probably not granted",
        )
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return fail("pop-out: $packageName has no launch intent")

        for ((name, options) in listOf(
            "miui" to { miuiOptions(packageName) },
            "freeform" to ::freeformOptions,
        )) {
            val bundle = runCatching(options).getOrNull() ?: continue
            val started = runCatching { context.startActivity(intent, bundle) }
                .onFailure { Log.d(TAG, "pop-out via $name threw", it) }
                .isSuccess
            if (started) {
                Log.i(TAG, "POP_OUT $packageName via $name")
                lastFailure = null
                return true
            }
        }
        return fail("pop-out: the system refused both floating-window launches for $packageName")
    }

    // HyperOS keeps the options its launcher uses for small windows in a framework helper.
    private fun miuiOptions(packageName: String): Bundle? {
        val helper = Class.forName("android.util.MiuiMultiWindowUtils")
        val candidates = helper.declaredMethods.filter { it.name == "getActivityOptions" }
        for (method in candidates.sortedBy { it.parameterTypes.size }) {
            val types = method.parameterTypes
            val args: Array<Any?> = when {
                types.contentEquals(arrayOf(Context::class.java, String::class.java, Boolean::class.javaPrimitiveType)) ->
                    arrayOf(context, packageName, true)
                types.contentEquals(
                    arrayOf(
                        Context::class.java,
                        String::class.java,
                        Boolean::class.javaPrimitiveType,
                        Boolean::class.javaPrimitiveType,
                    ),
                ) -> arrayOf(context, packageName, true, false)
                else -> continue
            }
            method.isAccessible = true
            val options = runCatching { method.invoke(null, *args) as? ActivityOptions }.getOrNull()
            if (options != null) return options.toBundle()
        }
        return null
    }

    private fun freeformOptions(): Bundle {
        val options = ActivityOptions.makeBasic()
        ActivityOptions::class.java
            .getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
            .invoke(options, WINDOWING_MODE_FREEFORM)
        return options.toBundle()
    }

    private fun frontPackage(): String? = recentPackages(context).firstOrNull()

    private fun fail(message: String): Boolean {
        lastFailure = message
        Log.w(TAG, message)
        runCatching { Toast.makeText(context, "Pop-out didn't work here", Toast.LENGTH_SHORT).show() }
        return false
    }

    companion object {
        /**
         * Packages of the most recently resumed apps, newest first and without repeats, skipped
         * the way upstream's app switching skips them: home apps, SystemUI, this app and system
         * components with no launcher entry. Home is not treated as "nothing in front", since
         * the swipe itself can bring the home app forward for a moment. Needs usage access.
         */
        fun recentPackages(context: Context): List<String> = runCatching {
            val usage = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@runCatching emptyList()
            val pm = context.packageManager
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val homePackages = buildSet {
                pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.let(::add)
                pm.queryIntentActivities(home, 0).forEach { add(it.activityInfo.packageName) }
            }
            val filter = WalkFilter(
                ownPackage = context.packageName,
                homePackages = homePackages,
                isSystem = { name ->
                    runCatching { (pm.getApplicationInfo(name, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
                        .getOrDefault(false)
                },
                hasLauncherEntry = { name ->
                    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    pm.queryIntentActivities(launcher.setPackage(name), 0).isNotEmpty()
                },
            )
            val now = System.currentTimeMillis()
            val events = usage.queryEvents(now - WINDOW_MS, now) ?: return@runCatching emptyList()
            val resumed = mutableListOf<String>()
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) resumed += event.packageName ?: continue
            }
            resumed.asReversed().distinct().filterNot(filter::skips)
        }.getOrDefault(emptyList())

        /** Whether usage access is granted, read from the app op like upstream does. */
        fun hasUsageAccess(context: Context): Boolean = runCatching {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName,
            ) == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)

        private const val TAG = "HyperGesture"
        private const val WINDOWING_MODE_FREEFORM = 5
        private const val WINDOW_MS = 30L * 60L * 1000L

        @Volatile
        var lastFailure: String? = null
            private set
    }
}
