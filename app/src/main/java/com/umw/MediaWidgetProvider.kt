package com.umw

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.widget.RemoteViews

class MediaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_CONTROL -> {
                val keyCode = intent.getIntExtra(EXTRA_KEY_CODE, 0)
                dispatchMediaKey(context, keyCode)
                Handler(Looper.getMainLooper()).postDelayed({
                    updateAllWidgets(context)
                }, 350)
            }
            ACTION_UPDATE -> updateAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_CONTROL = "com.umw.ACTION_CONTROL"
        const val ACTION_UPDATE = "com.umw.ACTION_UPDATE"
        const val EXTRA_KEY_CODE = "key_code"

        fun requestUpdate(context: Context) {
            context.sendBroadcast(
                Intent(context, MediaWidgetProvider::class.java).setAction(ACTION_UPDATE)
            )
        }

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MediaWidgetProvider::class.java)
            )
            for (id in ids) updateWidget(context, manager, id)
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_media_4x1)
            val controller = getActiveController(context)

            if (controller == null) {
                val notifGranted = isNotificationAccessGranted(context)
                views.setTextViewText(
                    R.id.title,
                    if (notifGranted) context.getString(R.string.no_playback)
                    else context.getString(R.string.permission_needed)
                )
                views.setTextViewText(R.id.artist, "")
                views.setImageViewResource(R.id.cover, R.drawable.ic_music_note)
                views.setImageViewResource(R.id.btn_play, R.drawable.ic_play)
                views.setOnClickPendingIntent(R.id.root, openAppIntent(context))
            } else {
                val md = controller.metadata
                val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                    ?: context.getString(R.string.unknown_track)
                val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                    ?: ""
                val art: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                    // Fallback: browser-based sources (Brave, Chrome) typically
                    // do NOT put the cover bitmap in MediaMetadata — only a URI
                    // we can't easily resolve. But they DO render it in their
                    // media notification, which our listener has already grabbed.
                    ?: MediaListenerService.getCachedCover(controller.packageName)

                views.setTextViewText(R.id.title, title)
                views.setTextViewText(R.id.artist, artist)

                if (art != null) {
                    views.setImageViewBitmap(R.id.cover, art)
                } else {
                    views.setImageViewResource(R.id.cover, R.drawable.ic_music_note)
                }

                val isPlaying =
                    controller.playbackState?.state == PlaybackState.STATE_PLAYING
                views.setImageViewResource(
                    R.id.btn_play,
                    if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                )

                // Tapping the cover/text opens the source app
                val launchIntent = controller.sessionActivity
                if (launchIntent != null) {
                    views.setOnClickPendingIntent(R.id.cover, launchIntent)
                    views.setOnClickPendingIntent(R.id.text_group, launchIntent)
                }
            }

            views.setOnClickPendingIntent(
                R.id.btn_prev,
                controlIntent(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            )
            views.setOnClickPendingIntent(
                R.id.btn_play,
                controlIntent(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            )
            views.setOnClickPendingIntent(
                R.id.btn_next,
                controlIntent(context, KeyEvent.KEYCODE_MEDIA_NEXT)
            )

            manager.updateAppWidget(widgetId, views)
        }

        private fun controlIntent(context: Context, keyCode: Int): PendingIntent {
            val intent = Intent(context, MediaWidgetProvider::class.java).apply {
                action = ACTION_CONTROL
                putExtra(EXTRA_KEY_CODE, keyCode)
            }
            return PendingIntent.getBroadcast(
                context,
                keyCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun openAppIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun dispatchMediaKey(context: Context, keyCode: Int) {
            val controller = getActiveController(context) ?: return
            controller.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            controller.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }

        private fun getActiveController(context: Context): MediaController? {
            if (!isNotificationAccessGranted(context)) return null
            return try {
                val manager =
                    context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val component = ComponentName(context, MediaListenerService::class.java)
                val sessions = manager.getActiveSessions(component)
                sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                    ?: sessions.firstOrNull()
            } catch (e: SecurityException) {
                null
            }
        }

        fun isNotificationAccessGranted(context: Context): Boolean {
            val cn = ComponentName(context, MediaListenerService::class.java)
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            return flat.split(":").any {
                ComponentName.unflattenFromString(it) == cn
            }
        }
    }
}
