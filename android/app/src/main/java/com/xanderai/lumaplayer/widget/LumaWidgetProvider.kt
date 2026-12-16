package com.xanderai.lumaplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.xanderai.lumaplayer.MainActivity
import com.xanderai.lumaplayer.R
import com.xanderai.lumaplayer.playback.LumaMediaService

class LumaWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.xanderai.lumaplayer.WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.xanderai.lumaplayer.WIDGET_NEXT"
        const val ACTION_PREV = "com.xanderai.lumaplayer.WIDGET_PREV"

        fun updateAllWidgets(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LumaWidgetProvider::class.java))
            if (ids.isEmpty()) return

            for (appWidgetId in ids) {
                val views = buildRemoteViews(context, title, subtitle, isPlaying)
                manager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_luma_player)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_subtitle, subtitle)
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (isPlaying) R.drawable.ic_pause_widget else R.drawable.ic_play_widget
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                10,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_play_pause, broadcastPending(context, ACTION_PLAY_PAUSE, 11))
            views.setOnClickPendingIntent(R.id.widget_next, broadcastPending(context, ACTION_NEXT, 12))
            views.setOnClickPendingIntent(R.id.widget_prev, broadcastPending(context, ACTION_PREV, 13))
            return views
        }

        private fun broadcastPending(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, LumaWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val player = LumaMediaService.activePlayer
        val meta = player?.currentMediaItem?.mediaMetadata
        updateAllWidgets(
            context = context,
            title = meta?.title?.toString() ?: context.getString(R.string.no_track_playing),
            subtitle = meta?.artist?.toString() ?: context.getString(R.string.tap_to_open),
            isPlaying = player?.isPlaying == true
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val serviceAction = when (intent.action) {
            ACTION_PLAY_PAUSE -> LumaMediaService.ACTION_PLAY_PAUSE
            ACTION_NEXT -> LumaMediaService.ACTION_NEXT
            ACTION_PREV -> LumaMediaService.ACTION_PREV
            else -> null
        } ?: return

        val serviceIntent = Intent(context, LumaMediaService::class.java).apply {
            action = serviceAction
        }
        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }
    }
}
