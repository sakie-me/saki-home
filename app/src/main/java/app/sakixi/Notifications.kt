package app.sakixi

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.StatusBarNotification

// Count the unread notifications of each app.
class NotificationWatcher : NotificationListenerService() {
    override fun onListenerConnected() { instance = this; recount() }
    override fun onListenerDisconnected() { if (instance === this) instance = null; Notifications.publish(emptyMap()) }
    override fun onNotificationPosted(sbn: StatusBarNotification) = recount()
    override fun onNotificationRemoved(sbn: StatusBarNotification) = recount()

    private fun recount() {
        val n = runCatching { activeNotifications }.getOrNull() ?: return
        val counts = HashMap<String, Int>()
        val ranking = runCatching { currentRanking }.getOrNull()
        val r = Ranking()
        for (s in n) {
            val f = s.notification.flags
            if (!s.isClearable || f and Notification.FLAG_ONGOING_EVENT != 0 || f and Notification.FLAG_GROUP_SUMMARY != 0) continue
            if (ranking != null && ranking.getRanking(s.key, r) && !r.canShowBadge()) continue
            val messages = s.notification.extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.size ?: 0
            val k = when {
                messages > 0 -> messages
                s.notification.number > 0 -> s.notification.number
                else -> 1
            }
            counts[s.packageName] = (counts[s.packageName] ?: 0) + k
        }
        Notifications.publish(counts)
    }

    companion object { @Volatile var instance: NotificationWatcher? = null }
}

data class NowPlaying(val title: String, val artist: String, val isPlaying: Boolean, val pkg: String)

object Notifications {
    private val mainHandler = Handler(Looper.getMainLooper())
    var badges: Map<String, Int> = emptyMap(); private set
    /** Runs on the main thread. */
    var onChange: (() -> Unit)? = null

    fun publish(m: Map<String, Int>) = mainHandler.post { badges = m; onChange?.invoke() }

    fun openAccessSettings(ctx: Context) = runCatching {
        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(ctx, NotificationWatcher::class.java).flattenToString()))
    }.isSuccess

    fun isGranted(ctx: Context): Boolean =
        ctx.getSystemService(android.app.NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(ctx, NotificationWatcher::class.java))

    // Readable only with the notification access.
    var nowPlaying: NowPlaying? = null; private set
    private var sessions: MediaSessionManager? = null
    private var controller: MediaController? = null
    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = rereadPlaying()
        override fun onMetadataChanged(metadata: MediaMetadata?) = rereadPlaying()
        override fun onSessionDestroyed() = rereadSessions()
    }
    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { rereadSessions() }
    private var appContext: Context? = null

    fun start(ctx: Context) {
        if (!isGranted(ctx)) return
        appContext = ctx.applicationContext
        val m = ctx.getSystemService(MediaSessionManager::class.java)
        sessions = m
        runCatching { m.addOnActiveSessionsChangedListener(sessionsListener, ComponentName(ctx, NotificationWatcher::class.java), mainHandler) }
        rereadSessions()
        // Android may put the listener to sleep: ask it to bind again.
        if (NotificationWatcher.instance == null) runCatching { NotificationListenerService.requestRebind(ComponentName(ctx, NotificationWatcher::class.java)) }
    }

    fun stop() {
        runCatching { sessions?.removeOnActiveSessionsChangedListener(sessionsListener) }
        controller?.unregisterCallback(controllerCallback); controller = null
        sessions = null
    }

    private fun rereadSessions() {
        val ctx = appContext ?: return
        val list = runCatching { sessions?.getActiveSessions(ComponentName(ctx, NotificationWatcher::class.java)) }.getOrNull().orEmpty()
        val c = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull { it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) != null }
        if (c?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(controllerCallback)
            controller = c
            c?.registerCallback(controllerCallback, mainHandler)
        }
        rereadPlaying()
    }

    private fun rereadPlaying() {
        val c = controller
        val title = c?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        nowPlaying = if (c == null || title.isNullOrBlank()) null else NowPlaying(
            title = title,
            artist = c.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            isPlaying = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            pkg = c.packageName,
        )
        onChange?.invoke()
    }

    fun playPause() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }
    fun next() { controller?.transportControls?.skipToNext() }
}
