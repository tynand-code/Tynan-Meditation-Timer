package com.example.chime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.LocalPrefsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ChimeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val config = LocalPrefsStore(appContext).getChimeConfig()
                if (config.enabled) {
                    MindfulChimeScheduler.scheduleNext(appContext, config)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
