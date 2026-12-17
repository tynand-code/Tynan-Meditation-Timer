package com.example.dnd

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import com.example.data.LocalPrefsStore

/**
 * Manages automatic Do Not Disturb mode during regular meditation timer sessions.
 * Uses INTERRUPTION_FILTER_ALARMS so incoming calls and pings are silenced while
 * YouTube Music media and the closing singing bowl remain clearly audible.
 */
class DoNotDisturbController(
    private val context: Context,
    private val localPrefsStore: LocalPrefsStore = LocalPrefsStore(context)
) {
    private val notificationManager: NotificationManager? =
        context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun isAccessGranted(): Boolean {
        return notificationManager?.isNotificationPolicyAccessGranted == true
    }

    fun openDndAccessSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open DND access settings", e)
        }
    }

    /**
     * Captures the device's current interruption filter and switches to Do Not Disturb.
     * Returns true if Do Not Disturb is active during this session.
     */
    suspend fun enableForMeditation(): Boolean {
        val nm = notificationManager ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false

        return try {
            val currentFilter = nm.currentInterruptionFilter
            if (currentFilter == NotificationManager.INTERRUPTION_FILTER_ALL ||
                currentFilter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
            ) {
                localPrefsStore.saveDndAppliedState(
                    applied = true,
                    previousFilter = NotificationManager.INTERRUPTION_FILTER_ALL
                )
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                true
            } else {
                // User already had Do Not Disturb enabled; leave it on and do not override on end
                localPrefsStore.saveDndAppliedState(applied = false, previousFilter = currentFilter)
                true
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing notification policy access while enabling DND", e)
            false
        } catch (e: Exception) {
            Log.w(TAG, "Error enabling DND for meditation", e)
            false
        }
    }

    /**
     * Restores the device's previous interruption filter if Stillbell was the one that enabled DND.
     */
    suspend fun restoreAfterMeditation() {
        val nm = notificationManager ?: return
        val saved = localPrefsStore.getSavedDndState()
        if (!saved.dndAppliedByApp) return

        try {
            if (nm.isNotificationPolicyAccessGranted) {
                val restoreFilter = if (saved.previousFilter > 0) {
                    saved.previousFilter
                } else {
                    NotificationManager.INTERRUPTION_FILTER_ALL
                }
                nm.setInterruptionFilter(restoreFilter)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error restoring DND state after meditation", e)
        } finally {
            localPrefsStore.saveDndAppliedState(applied = false, previousFilter = -1)
        }
    }

    private companion object {
        const val TAG = "DndController"
    }
}
