package com.concertwhiz.app.core.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.concertwhiz.app.domain.model.normalizeArtistName
import com.concertwhiz.app.domain.repository.ArtistRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Watches active Android media sessions (YouTube Music, Spotify, Apple Music, etc.)
 * and media notifications to automatically log plays into Room and boost artist affinity.
 */
class MediaNotificationListenerService : NotificationListenerService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ListenerEntryPoint {
        fun artistRepository(): ArtistRepository
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaSessionManager: MediaSessionManager? = null
    private val trackedControllers = mutableMapOf<MediaController, MediaController.Callback>()

    private var lastRecordedKey: String? = null
    private var lastRecordedAtMs: Long = 0L

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            attachToControllers(controllers.orEmpty())
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        mediaSessionManager = manager
        val component = ComponentName(this, MediaNotificationListenerService::class.java)
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
            attachToControllers(manager.getActiveSessions(component))
        }
    }

    override fun onListenerDisconnected() {
        detachAllControllers()
        mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        detachAllControllers()
        mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg !in KNOWN_MUSIC_PACKAGES) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() || text.isBlank()) return

        // Most music players put Track in EXTRA_TITLE and Artist (or "Artist — Album") in EXTRA_TEXT
        val rawArtist = text.substringBefore(" — ").substringBefore(" • ").substringBefore(" - ").trim()
        recordIfNew(rawArtist = rawArtist, trackTitle = title)
    }

    private fun attachToControllers(controllers: List<MediaController>) {
        detachAllControllers()
        for (controller in controllers) {
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    handleControllerUpdate(controller, metadata, controller.playbackState)
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    handleControllerUpdate(controller, controller.metadata, state)
                }
            }
            controller.registerCallback(callback)
            trackedControllers[controller] = callback
            handleControllerUpdate(controller, controller.metadata, controller.playbackState)
        }
    }

    private fun detachAllControllers() {
        trackedControllers.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
        trackedControllers.clear()
    }

    private fun handleControllerUpdate(
        controller: MediaController,
        metadata: MediaMetadata?,
        state: PlaybackState?
    ) {
        if (metadata == null) return
        val isPlaying = state?.state == PlaybackState.STATE_PLAYING
        if (!isPlaying) return

        val pkg = controller.packageName.orEmpty()
        if (pkg !in KNOWN_MUSIC_PACKAGES) return

        val rawArtist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: return
        val trackTitle = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        if (trackTitle.isBlank()) return

        recordIfNew(rawArtist = rawArtist, trackTitle = trackTitle)
    }

    private fun recordIfNew(rawArtist: String, trackTitle: String) {
        val cleanedArtist = cleanArtistName(rawArtist)
        if (cleanedArtist.isBlank()) return

        // In-memory dedupe only so pause/resume of the same track doesn't double-count frequency.
        // No track names or play timestamps are ever persisted to disk.
        val key = "${normalizeArtistName(cleanedArtist)}|${trackTitle.lowercase().trim()}"
        val now = android.os.SystemClock.elapsedRealtime()
        if (key == lastRecordedKey && (now - lastRecordedAtMs) < DEDUPE_WINDOW_MS) {
            return
        }
        lastRecordedKey = key
        lastRecordedAtMs = now

        val repo = EntryPointAccessors.fromApplication(
            applicationContext,
            ListenerEntryPoint::class.java
        ).artistRepository()

        serviceScope.launch {
            repo.recordArtistListen(artistName = cleanedArtist, trackTitle = trackTitle)
        }
    }

    companion object {
        private const val DEDUPE_WINDOW_MS = 3 * 60 * 1000L // 3 minutes

        private val KNOWN_MUSIC_PACKAGES = setOf(
            "com.google.android.apps.youtube.music",
            "com.spotify.music",
            "com.apple.android.music",
            "com.aspiro.tidal",
            "com.amazon.mp3",
            "com.soundcloud.android",
            "com.pandora.android",
            "deezer.android.app",
            "tv.plex.labs.plexamp",
            "com.maxmpz.audioplayer",
            "in.krosbits.musicolet",
            "com.sec.android.app.music",
            "app.symfonik.music.player",
            "com.piyush.music"
        )

        fun cleanArtistName(raw: String): String {
            var cleaned = raw.trim()
            cleaned = cleaned.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            cleaned = cleaned.replace(Regex("\\s*Official\\s*(Artist\\s*)?Channel$", RegexOption.IGNORE_CASE), "")
            cleaned = cleaned.replace(Regex("VEVO$", RegexOption.IGNORE_CASE), "")
            cleaned = cleaned.replace(Regex("\\s*[\\(\\[]?(feat\\.|ft\\.|featuring)\\s+.*$", RegexOption.IGNORE_CASE), "")
            return cleaned.trim()
        }

        private fun friendlyAppName(pkg: String): String = when (pkg) {
            "com.google.android.apps.youtube.music" -> "YouTube Music"
            "com.spotify.music" -> "Spotify"
            "com.apple.android.music" -> "Apple Music"
            "com.aspiro.tidal" -> "Tidal"
            "com.amazon.mp3" -> "Amazon Music"
            "com.soundcloud.android" -> "SoundCloud"
            "com.pandora.android" -> "Pandora"
            "deezer.android.app" -> "Deezer"
            "tv.plex.labs.plexamp" -> "Plexamp"
            else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
