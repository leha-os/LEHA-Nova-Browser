/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.media

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.leha.nova.BrowserActivity
import com.leha.nova.NovaApp
import com.leha.nova.R

/** Keeps playback alive in the background and shows the sleep timer. */
class MediaService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var title = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                SleepTimer.fire()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CANCEL_TIMER -> SleepTimer.cancel()
            else -> title = intent?.getStringExtra(EXTRA_TITLE) ?: title
        }
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, build(), type)
        handler.removeCallbacks(refresh)
        handler.postDelayed(refresh, 30_000)
        return START_NOT_STICKY
    }

    private val refresh = object : Runnable {
        override fun run() {
            getSystemService(android.app.NotificationManager::class.java).notify(NOTIFICATION_ID, build())
            handler.postDelayed(this, 30_000)
        }
    }

    private fun build(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, BrowserActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(this, 1, Intent(this, MediaService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val remaining = SleepTimer.remainingMinutes()
        val text = if (remaining > 0) getString(R.string.sleep_remaining, remaining) else getString(R.string.playing_background)
        val b = NotificationCompat.Builder(this, NovaApp.CH_MEDIA)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(title.ifBlank { getString(R.string.app_name) })
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, getString(R.string.stop), stop)
        if (remaining > 0) {
            val cancel = PendingIntent.getService(this, 2, Intent(this, MediaService::class.java).setAction(ACTION_CANCEL_TIMER), PendingIntent.FLAG_IMMUTABLE)
            b.addAction(0, getString(R.string.cancel_timer), cancel)
        }
        return b.build()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        running = false
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 7001
        private const val EXTRA_TITLE = "title"
        private const val ACTION_STOP = "stop"
        private const val ACTION_CANCEL_TIMER = "cancel_timer"
        @Volatile var running = false
            private set

        fun start(context: Context, title: String) {
            running = true
            val i = Intent(context, MediaService::class.java).putExtra(EXTRA_TITLE, title)
            runCatching { context.startForegroundService(i) }
        }

        fun refresh(context: Context) {
            if (running) runCatching { context.startService(Intent(context, MediaService::class.java)) }
        }

        fun stop(context: Context) {
            running = false
            context.stopService(Intent(context, MediaService::class.java))
        }

        fun stopIfIdle(context: Context) {
            if (running && !SleepTimer.active) stop(context)
        }
    }
}

/** Stops media playback after a delay. */
object SleepTimer {
    private val handler = Handler(Looper.getMainLooper())
    private var endAt = 0L
    var onFire: (() -> Unit)? = null
    val active get() = endAt > System.currentTimeMillis()

    fun start(minutes: Int, context: Context) {
        endAt = System.currentTimeMillis() + minutes * 60_000L
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ fire() }, minutes * 60_000L)
        MediaService.refresh(context)
    }

    fun remainingMinutes(): Int = if (!active) 0 else ((endAt - System.currentTimeMillis()) / 60_000L + 1).toInt()

    fun cancel() {
        endAt = 0
        handler.removeCallbacksAndMessages(null)
    }

    fun fire() {
        endAt = 0
        handler.removeCallbacksAndMessages(null)
        onFire?.invoke()
    }
}
