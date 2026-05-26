package com.umw

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.session.MediaSession
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Granting "Notification access" to this service unlocks two things:
 *
 *  1. MediaSessionManager.getActiveSessions() returns sessions of OTHER apps
 *     (Chrome, Brave, Spotify, Deezer...). Required entitlement.
 *
 *  2. We can intercept media-style notifications and extract the cover art
 *     bitmap from them. This is the ONLY reliable way to get cover art when
 *     the source is a browser (Brave/Chrome) — browsers don't put the bitmap
 *     in MediaMetadata, only a URL that other apps can't easily resolve.
 *     But they DO render the cover in their notification → we grab it there.
 */
class MediaListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Scan whatever's already posted (we missed those events).
        activeNotifications?.forEach { processNotification(it) }
        MediaWidgetProvider.requestUpdate(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let { processNotification(it) }
        MediaWidgetProvider.requestUpdate(applicationContext)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.let {
            // If a media notif goes away, clear its cached cover so the widget
            // doesn't show a stale image after playback stops.
            if (isMediaNotification(it.notification)) {
                coverCache.remove(it.packageName)
            }
        }
        MediaWidgetProvider.requestUpdate(applicationContext)
    }

    private fun processNotification(sbn: StatusBarNotification) {
        val notif = sbn.notification ?: return
        if (!isMediaNotification(notif)) return

        val bitmap = extractLargeIcon(notif) ?: return
        coverCache[sbn.packageName] = bitmap
    }

    private fun isMediaNotification(notif: Notification?): Boolean {
        notif ?: return false
        val template = notif.extras?.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        if (template.contains("MediaStyle", ignoreCase = true)) return true
        // Some apps don't set EXTRA_TEMPLATE but do attach a session token.
        @Suppress("DEPRECATION")
        val token = notif.extras?.get(Notification.EXTRA_MEDIA_SESSION)
        return token is MediaSession.Token
    }

    private fun extractLargeIcon(notif: Notification): Bitmap? {
        notif.extras?.let { extras ->
            // Bitmap variants (older path, but still populated by many apps including Chrome/Brave)
            @Suppress("DEPRECATION")
            (extras.getParcelable<Bitmap?>(Notification.EXTRA_LARGE_ICON_BIG))?.let { return it }
            @Suppress("DEPRECATION")
            (extras.getParcelable<Bitmap?>(Notification.EXTRA_LARGE_ICON))?.let { return it }
        }
        // Icon variant (API 23+) — Brave/Chrome usually go through this on modern Android
        notif.getLargeIcon()?.let { icon ->
            try {
                val drawable: Drawable? = icon.loadDrawable(applicationContext)
                drawable?.let { return drawableToBitmap(it) }
            } catch (_: Throwable) { /* fall through */ }
        }
        @Suppress("DEPRECATION")
        notif.largeIcon?.let { return it }
        return null
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap? {
        if (drawable is BitmapDrawable) return drawable.bitmap
        val w = drawable.intrinsicWidth.coerceAtLeast(1)
        val h = drawable.intrinsicHeight.coerceAtLeast(1)
        return try {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        // Keyed by source package name. Updated on each media-style notification post.
        private val coverCache = mutableMapOf<String, Bitmap>()

        fun getCachedCover(packageName: String): Bitmap? = coverCache[packageName]
    }
}
