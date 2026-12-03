package com.wibtech.fiat500l

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService

data class NowPlayingInfo(
    val title: String,
    val artist: String,
    val sourceApp: String,
    val isPlaying: Boolean,
    val albumArt: android.graphics.Bitmap?
)

class MediaNotificationListener : NotificationListenerService() {
    companion object {
        fun getActiveMedia(context: Context): NowPlayingInfo? {
            return try {
                val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val component = ComponentName(context, MediaNotificationListener::class.java)
                val controllers: List<MediaController> = msm.getActiveSessions(component)
                val active = controllers.firstOrNull {
                    it.playbackState?.state == PlaybackState.STATE_PLAYING
                } ?: controllers.firstOrNull() ?: return null

                val meta = active.metadata
                val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Active Audio"
                val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: active.packageName
                val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                val playing = active.playbackState?.state == PlaybackState.STATE_PLAYING
                val appLabel = when {
                    active.packageName.contains("spotify", true) -> "SPOTIFY"
                    active.packageName.contains("youtube", true) -> "YOUTUBE MUSIC"
                    active.packageName.contains("radio", true) -> "FM RADIO"
                    else -> "MEDIA"
                }
                NowPlayingInfo(title, artist, appLabel, playing, art)
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        }
    }
}
