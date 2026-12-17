package com.example.audio

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent

object ExternalAudioController {
    private const val TAG = "ExternalAudioCtrl"
    private const val YT_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"
    private const val YT_MUSIC_WEB_HOME = "https://music.youtube.com"

    fun isYouTubeMusicInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getLaunchIntentForPackage(YT_MUSIC_PACKAGE) != null
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens YouTube Music directly or launches a specific saved YouTube Music playlist/track URL.
     * Returns true if an activity was launched.
     */
    fun launchYouTubeMusic(context: Context, playlistUrl: String? = null): Boolean {
        val trimmedUrl = playlistUrl?.trim()?.takeIf { it.isNotEmpty() }
        val appContext = context.applicationContext

        if (trimmedUrl != null) {
            val uri = Uri.parse(trimmedUrl)
            val targeted = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(YT_MUSIC_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(appContext, targeted)) return true

            val fallbackView = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return tryStart(appContext, fallbackView)
        }

        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(YT_MUSIC_PACKAGE)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launchIntent != null && tryStart(appContext, launchIntent)) return true

        val webFallback = Intent(Intent.ACTION_VIEW, Uri.parse(YT_MUSIC_WEB_HOME)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStart(appContext, webFallback)
    }

    /**
     * Pauses background media players (such as YouTube Music) by acquiring exclusive audio focus
     * and dispatching a standard media pause key event.
     */
    fun pauseExternalMusic(context: Context) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

            // 1. Dispatch standard MEDIA_PAUSE event
            val eventTime = SystemClock.uptimeMillis()
            val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
            val upEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
            audioManager.dispatchMediaKeyEvent(downEvent)
            audioManager.dispatchMediaKeyEvent(upEvent)

            // 2. Request exclusive audio focus to guarantee background music pauses cleanly
            val focusListener = AudioManager.OnAudioFocusChangeListener { }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(focusListener)
                    .build()
                audioManager.requestAudioFocus(focusRequest)
                // Release focus right after forcing pause so we don't hold focus permanently
                audioManager.abandonAudioFocusRequest(focusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    focusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(focusListener)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to pause external audio", e)
        }
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (e: Exception) {
            Log.w(TAG, "Unable to launch YouTube Music intent", e)
            false
        }
    }
}
