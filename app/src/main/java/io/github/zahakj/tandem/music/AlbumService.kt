package io.github.zahakj.tandem.music

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.util.Log
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

/**
 * What Android needs to let a song go on behind a game or with the screen off, and to show and steer it: a media playback
 * service, there only while a song sounds, and Android's own media session (the headset's buttons, the controls in the
 * notification shade), there until the song is put away. [Album] is what plays; this only carries its words.
 */
class AlbumService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android wants the notification even from a service that stops at once.
        val ok = runCatching { startForeground(NOTE, note(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) }
            .onFailure { Log.w(TAG, "Music: no service: ${it.javaClass.simpleName}") }.isSuccess
        up = this
        if (!ok || !wanted) { up = null; if (ok) stopForeground(if (session == null) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH); stopSelf() }
        return START_NOT_STICKY
    }

    override fun onDestroy() { if (up === this) up = null; super.onDestroy() }

    companion object {
        private const val TAG = "Tandem"
        private const val CHANNEL = "tandem-music"
        private const val NOTE = 7312
        private const val ACTION = "io.github.zahakj.tandem.music."
        private var up: AlbumService? = null
        private var wanted = false
        private var session: MediaSession? = null
        private var buttons: BroadcastReceiver? = null

        fun start(ctx: Context?) {
            if (ctx == null) return
            wanted = true
            session(ctx)
            tell(ctx)
            if (up == null) runCatching { ctx.startForegroundService(Intent(ctx, AlbumService::class.java)) }
                .onFailure { Log.w(TAG, "Music: Android doesn't let the service start now: ${it.javaClass.simpleName}") }
        }

        /** Paused: the service ends; the notification stays, to go on from it. */
        fun quiet(ctx: Context?) {
            if (!wanted) return
            wanted = false
            up?.run { stopForeground(STOP_FOREGROUND_DETACH); stopSelf() }
            tell(ctx)
        }

        /** Put away: nothing of it is left. */
        fun gone(ctx: Context?) {
            wanted = false
            up?.run { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
            session?.run { isActive = false; release() }
            session = null
            cover = null
            if (ctx == null) return
            buttons?.let { runCatching { ctx.unregisterReceiver(it) } }
            buttons = null
            runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTE) }
        }

        /** The song or its state changed: Android is told once; it counts the seconds by itself. */
        fun tell(ctx: Context?) {
            val s = session ?: return
            val p = Album.now ?: return
            val state = if (p.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            var can = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP
            if (p.own == null) can = can or PlaybackState.ACTION_SEEK_TO
            s.setPlaybackState(PlaybackState.Builder().setActions(can).setState(state, if (p.own == null) Album.position() else PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (p.playing) 1f else 0f).build())
            s.setMetadata(
                MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, p.title).putString(MediaMetadata.METADATA_KEY_ARTIST, p.artist)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, p.album).putLong(MediaMetadata.METADATA_KEY_DURATION, if (p.own == null) p.ms else -1)
                    .apply { cover?.takeIf { it.first == coverOf(p) }?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it.second) } }.build(),
            )
            if (ctx != null && (wanted || !p.playing)) runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTE, note(ctx)) }
            if (ctx != null && cover?.first != coverOf(p)) MusicCovers.small(ctx, p) { b -> if (session != null && b != null) { cover = coverOf(p) to b; Album.now?.takeIf { coverOf(it) == coverOf(p) }?.let { tell(ctx) } } }
        }

        /** The one cover Android shows, small, by the album it belongs to. */
        private var cover: Pair<String, android.graphics.Bitmap>? = null
        private fun coverOf(p: Playing) = p.own ?: MusicCovers.keyOf(p.tune!!)

        private fun session(ctx: Context) {
            if (session != null) return
            session = MediaSession(ctx, "Tandem").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() = Album.resume()
                    override fun onPause() = Album.pause()
                    override fun onSkipToNext() = Album.next()
                    override fun onSkipToPrevious() = Album.previous()
                    override fun onSeekTo(pos: Long) = Album.seek(pos)
                    override fun onStop() = io.github.zahakj.tandem.ui.Music.stopMusic()
                })
                setSessionActivity(open(ctx))
                isActive = true
            }
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    when (i.action) {
                        AudioManager.ACTION_AUDIO_BECOMING_NOISY -> Album.unplugged()
                        ACTION + "previous" -> Album.previous()
                        ACTION + "toggle" -> Album.playPause()
                        ACTION + "next" -> Album.next()
                        ACTION + "gone" -> if (Album.now?.playing == false) Album.stop()
                    }
                }
            }
            val f = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            for (a in listOf("previous", "toggle", "next", "gone")) f.addAction(ACTION + a)
            androidx.core.content.ContextCompat.registerReceiver(ctx, r, f, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
            buttons = r
        }

        private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 0, MainActivity.frontIntent(ctx), PendingIntent.FLAG_IMMUTABLE)
        private fun press(ctx: Context, what: String) = PendingIntent.getBroadcast(ctx, what.hashCode(), Intent(ACTION + what).setPackage(ctx.packageName), PendingIntent.FLAG_IMMUTABLE)

        private fun note(ctx: Context): Notification {
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, Tx.s(R.string.music_title), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
            )
            val p = Album.now
            fun act(icon: Int, words: Int, what: String) = Notification.Action.Builder(Icon.createWithResource(ctx, icon), Tx.s(words), press(ctx, what)).build()
            return Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(p?.title ?: Tx.s(R.string.music_title)).setContentText(p?.artist)
                .setLargeIcon(cover?.takeIf { p != null && it.first == coverOf(p) }?.second)
                .setContentIntent(open(ctx)).setDeleteIntent(press(ctx, "gone")).setOngoing(p?.playing == true).setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_TRANSPORT)
                .addAction(act(android.R.drawable.ic_media_previous, R.string.music_previous, "previous"))
                .addAction(if (p?.playing == true) act(android.R.drawable.ic_media_pause, R.string.music_pause, "toggle") else act(android.R.drawable.ic_media_play, R.string.music_play, "toggle"))
                .addAction(act(android.R.drawable.ic_media_next, R.string.music_next, "next"))
                .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1, 2)).build()
        }
    }
}
