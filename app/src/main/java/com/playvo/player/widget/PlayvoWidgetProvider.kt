package com.playvo.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.playvo.player.MainActivity
import com.playvo.player.R
import com.playvo.player.player.MediaXPlaybackService

data class WidgetPlaybackSnapshot(
    val title: String = "Playo",
    val subtitle: String = "Tap to open library",
    val isPlaying: Boolean = false,
    val hasActiveMedia: Boolean = false
)

class PlayvoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val state = readSnapshot(context)
        val views = buildRemoteViews(context, state)
        appWidgetIds.forEach { widgetId ->
            runCatching { appWidgetManager.updateAppWidget(widgetId, views) }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val serviceAction = when (intent.action) {
            ACTION_WIDGET_PLAY_PAUSE -> MediaXPlaybackService.ACTION_WIDGET_PLAY_PAUSE
            ACTION_WIDGET_NEXT -> MediaXPlaybackService.ACTION_WIDGET_NEXT
            ACTION_WIDGET_PREVIOUS -> MediaXPlaybackService.ACTION_WIDGET_PREVIOUS
            else -> null
        } ?: return

        val snapshot = readSnapshot(context)
        if (!snapshot.hasActiveMedia) {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            runCatching { context.startActivity(openAppIntent) }
            return
        }

        val serviceIntent = MediaXPlaybackService.attachInternalAuthNonce(
            context,
            Intent(context, MediaXPlaybackService::class.java).apply {
                action = serviceAction
            }
        )
        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }.onFailure {
            runCatching { context.startService(serviceIntent) }
        }
    }

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.playvo.player.widget.ACTION_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.playvo.player.widget.ACTION_NEXT"
        const val ACTION_WIDGET_PREVIOUS = "com.playvo.player.widget.ACTION_PREVIOUS"

        private const val PREFS_NAME = "playvo_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_SUBTITLE = "subtitle"
        private const val KEY_IS_PLAYING = "is_playing"
        private const val KEY_HAS_MEDIA = "has_media"

        fun saveAndUpdateAll(
            context: Context,
            title: String?,
            subtitle: String?,
            isPlaying: Boolean,
            hasActiveMedia: Boolean
        ) {
            val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: "Playo"
            val resolvedSubtitle = if (hasActiveMedia) {
                subtitle?.takeIf { it.isNotBlank() } ?: "Ready to play"
            } else {
                "Tap to open library"
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TITLE, resolvedTitle)
                .putString(KEY_SUBTITLE, resolvedSubtitle)
                .putBoolean(KEY_IS_PLAYING, isPlaying)
                .putBoolean(KEY_HAS_MEDIA, hasActiveMedia)
                .apply()

            refreshAllWidgets(
                context,
                WidgetPlaybackSnapshot(
                    title = resolvedTitle,
                    subtitle = resolvedSubtitle,
                    isPlaying = isPlaying,
                    hasActiveMedia = hasActiveMedia
                )
            )
        }

        fun readSnapshot(context: Context): WidgetPlaybackSnapshot {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return WidgetPlaybackSnapshot(
                title = prefs.getString(KEY_TITLE, null)?.ifBlank { null } ?: "Playo",
                subtitle = prefs.getString(KEY_SUBTITLE, null)?.ifBlank { null } ?: "Tap to open library",
                isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false),
                hasActiveMedia = prefs.getBoolean(KEY_HAS_MEDIA, false)
            )
        }

        fun refreshAllWidgets(
            context: Context,
            snapshot: WidgetPlaybackSnapshot = readSnapshot(context)
        ) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, PlayvoWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return
                val views = buildRemoteViews(context, snapshot)
                ids.forEach { widgetId ->
                    manager.updateAppWidget(widgetId, views)
                }
            }
        }

        fun buildRemoteViews(
            context: Context,
            snapshot: WidgetPlaybackSnapshot
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_playvo_player)
            views.setTextViewText(R.id.widget_title, snapshot.title)
            views.setTextViewText(R.id.widget_subtitle, snapshot.subtitle)
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (snapshot.hasActiveMedia) {
                    putExtra(MainActivity.EXTRA_OPEN_ACTIVE_PLAYER, true)
                }
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                9500,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)

            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                createActionPendingIntent(context, ACTION_WIDGET_PREVIOUS, 9501)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                createActionPendingIntent(context, ACTION_WIDGET_PLAY_PAUSE, 9502)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                createActionPendingIntent(context, ACTION_WIDGET_NEXT, 9503)
            )
            return views
        }

        private fun createActionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, PlayvoWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
