package app.enotone.playback

import android.content.Intent
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.enotone.android.SourceEndpoint
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Media3 owns the playlist. Only hashed IDs and numeric state are checkpointed.
 * Queue layout and small position writes run on one serialized I/O executor.
 */
open class EnoTonePlaybackService : MediaSessionService() {
    private lateinit var playback: PreviewAudioPlayback
    private lateinit var session: MediaSession
    private val localBinder = LocalBinder()
    private val io = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val store by lazy { QueueStateFileStore(applicationContext) }
    private val positionThrottle = QueueWriteThrottle(QueueMonotonicClock {
        SystemClock.elapsedRealtime()
    })
    private var activeRevision: String? = null
    private var layoutWritePending = false
    private var pendingLayoutRevision: String? = null
    private var pendingLayoutWrite: CompletableFuture<Boolean>? = null
    private var layoutGeneration = 0L
    private var queueMutation = false

    /**
     * Служба уничтожена: `io` уже закрыт. Отложенные записи позиции приходят
     * на main после `onDestroy`, и `io.execute` на закрытом исполнителе бросает
     * `RejectedExecutionException` — это был краш при закрытии.
     */
    @Volatile
    private var destroyed = false

    private var pendingPositionSave: Runnable? = null

    private val periodicSave = object : Runnable {
        override fun run() {
            if (playback.player.isPlaying) savePosition()
            handler.postDelayed(this, 12_000L)
        }
    }

    private val persistenceListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            playback.queueNavigation.onMediaItemTransition(reason)
            if (!queueMutation && mediaItem != null) savePosition(urgent = true)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!queueMutation && !playWhenReady) savePosition()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            if (!queueMutation) savePosition(urgent = true)
        }

        // Аудит п. 4: перемотка (с экрана, из уведомления или гарнитуры) сохраняется и на паузе;
        // периодическое сохранение работает только во время воспроизведения.
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (PlaybackSeekPolicy.isUserSeek(reason)) playback.queueNavigation.onPositionDiscontinuity(reason)
            if (!queueMutation && PlaybackSeekPolicy.isUserSeek(reason)) savePosition(urgent = true)
        }
    }

    /**
     * Постановка записи в `io` с защитой от закрытого исполнителя. После
     * `onDestroy` отложенные задачи на main ещё могут сработать; вместо краша
     * они просто игнорируются — данные к этому моменту уже сохранены.
     */
    private fun submitIo(block: () -> Unit) {
        if (destroyed) return
        try {
            io.execute(block)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // Служба уничтожена между проверкой и постановкой задачи.
        }
    }

    /** Snapshot only the small current-item fields on main; never scan 3590 IDs. */
    private fun savePosition(urgent: Boolean = false) {
        if (destroyed) return
        if (layoutWritePending) return
        val revision = activeRevision ?: return
        val snapshot = playback.snapshotPosition(revision, System.currentTimeMillis()) ?: return
        val delay = positionThrottle.delayMs(urgent)
        pendingPositionSave?.let(handler::removeCallbacks)
        pendingPositionSave = null
        if (delay > 0L) {
            val task = Runnable { pendingPositionSave = null; savePosition() }
            pendingPositionSave = task
            handler.postDelayed(task, delay)
        } else {
            positionThrottle.markWritten()
            submitIo {
                try { store.writePosition(snapshot) } catch (_: Exception) {
                    // Never log file contents or private source details.
                }
            }
        }
    }

    /**
     * New queue/shuffle: change revision before any position event, then
     * serialize layout BEFORE the small checkpoint on the same I/O executor.
     */
    private fun saveLayoutAndPosition() {
        val nextRevision = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val layout = playback.snapshotLayout(nextRevision, now)
        val position = playback.snapshotPosition(nextRevision, now)
        if (layout == null || position == null || destroyed) return
        val generation = ++layoutGeneration
        val completion = CompletableFuture<Boolean>()
        pendingLayoutRevision = nextRevision
        pendingLayoutWrite = completion
        layoutWritePending = true
        pendingPositionSave?.let(handler::removeCallbacks)
        pendingPositionSave = null
        submitIo {
            val completed = runCatching {
                store.writeLayoutAndPosition(layout, position)
            }.isSuccess
            completion.complete(completed)
            handler.post {
                if (generation == layoutGeneration) {
                    // The current revision advances only after both files exist.
                    if (completed) activeRevision = nextRevision
                    if (pendingLayoutRevision == nextRevision) {
                        pendingLayoutRevision = null
                        pendingLayoutWrite = null
                    }
                    layoutWritePending = false
                    if (completed) savePosition(urgent = true)
                }
            }
        }
    }

    /** Must be called from Dispatchers.IO; never open a network connection. */
    fun readSavedQueue(): PersistedQueueState? = store.read()

    /** The caller already checked the opted-in vault, Room and account source. */
    @Suppress("LongParameterList") // Endpoint добавлен по ADR-0106 к существующей подписи.
    fun restoreQueue(
        email: String,
        password: String,
        tracks: List<QueueTrack>,
        state: PersistedQueueState,
        useTemporaryCache: Boolean,
        filteredMissingTracks: Boolean,
        endpoint: SourceEndpoint = SourceEndpoint.MAILRU_ALL_MUSIC,
    ): Boolean {
        if (playback.logicalQueueSize > 0 || tracks.isEmpty() ||
            tracks.map { it.id } != state.trackIds) return false
        queueMutation = true
        try {
            playback.restoreQueue(email, password, tracks, state, useTemporaryCache, endpoint)
        } finally {
            queueMutation = false
        }
        if (filteredMissingTracks) saveLayoutAndPosition()
        else {
            activeRevision = state.queueRevision
            savePosition(urgent = true)
        }
        return true
    }

    inner class LocalBinder : Binder() {
        fun service(): EnoTonePlaybackService = this@EnoTonePlaybackService
    }

    override fun onCreate() {
        super.onCreate()
        playback = createPlayback()
        // Каталог до 512 МиБ и SQLite: готовим в фоне, иначе первый playQueue
        // блокировал главный поток (A-13), а сбой кэша блокировал музыку (A-14).
        playback.prepareTransientCache()
        // The callback fires after the player's full shuffle permutation exists.
        // Listener registration order must never determine persistence correctness.
        playback.onShuffleLayoutReady = { if (!queueMutation) saveLayoutAndPosition() }
        playback.player.addListener(persistenceListener)
        handler.postDelayed(periodicSave, 12_000L)
        val builder = MediaSession.Builder(
            this,
            // Кнопки уведомления, гарнитуры и Bluetooth идут в Player.play() напрямую:
            // без обёртки выход из ошибки работал бы только внутри приложения.
            ErrorRecoveringPlayer(
                playback.player,
                { playback.resume() },
                onNextRequested = { playback.seekToNextInPlaybackOrder() },
                onPreviousRequested = { playback.seekToPreviousInPlaybackOrder() },
            ),
        )
        // Без session activity нажатие на уведомление ничего не открывает (дефект Huawei 2026-11-13).
        PlayerLaunchIntent.pendingIntent(this)?.let(builder::setSessionActivity)
        session = builder.build()
        addSession(session)
    }

    /** Construction seam for deterministic service tests with local data sources. */
    protected open fun createPlayback(): PreviewAudioPlayback = PreviewAudioPlayback(this)

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == ACTION_LOCAL_BIND) localBinder else super.onBind(intent)

    val player: Player get() = playback.player

    @Suppress("LongParameterList") // Endpoint добавлен по ADR-0106 к существующей подписи.
    fun playQueue(
        email: String,
        password: String,
        tracks: List<QueueTrack>,
        selectedId: String,
        useTemporaryCache: Boolean,
        sourceKey: String,
        endpoint: SourceEndpoint = SourceEndpoint.MAILRU_ALL_MUSIC,
    ) {
        queueMutation = true
        try {
            playback.playQueue(email, password, tracks, selectedId, useTemporaryCache, sourceKey, endpoint)
        } finally {
            queueMutation = false
        }
        saveLayoutAndPosition()
    }

    /** MediaSession next/previous continues to use native timeline navigation. */
    fun insertNext(tracks: List<QueueTrack>): QueueEditResult =
        editQueue(tracks, QueueEdit.PlayNext(tracks.map { it.id }))

    fun append(tracks: List<QueueTrack>): QueueEditResult =
        editQueue(tracks, QueueEdit.Append(tracks.map { it.id }))

    private fun editQueue(tracks: List<QueueTrack>, edit: QueueEdit): QueueEditResult {
        if (playback.logicalQueueSize == 0) {
            // No credentials are retained after Stop; the ViewModel starts a
            // fresh queue with its verified in-memory credentials.
            return QueueEditResult(QueueEditStatus.UNAVAILABLE)
        }
        queueMutation = true
        val result = try {
            playback.editQueue(tracks, edit)
        } catch (_: Exception) {
            QueueEditResult(QueueEditStatus.FAILED)
        } finally {
            queueMutation = false
        }
        if (result.count > 0) saveLayoutAndPosition()
        return result
    }

    val hasNext: Boolean get() = queueSnapshot?.let {
        (playback.player.repeatMode == Player.REPEAT_MODE_ALL && it.trackIds.isNotEmpty()) ||
            it.currentIndex + 1 in it.trackIds.indices
    } ?: playback.player.hasNextMediaItem()
    val hasPrevious: Boolean get() = queueSnapshot?.let {
        (playback.player.repeatMode == Player.REPEAT_MODE_ALL && it.trackIds.isNotEmpty()) ||
            it.currentIndex - 1 in it.trackIds.indices
    } ?: playback.player.hasPreviousMediaItem()
    val queueSize: Int get() = playback.logicalQueueSize
    val queuePosition: Int get() = playback.logicalQueuePosition
    val queueSnapshot: PlaybackQueueSnapshot? get() = playback.queueSnapshot()
    val loadedQueueSize: Int get() = playback.loadedQueueSize
    val currentTrackFullyCached: Boolean get() = playback.currentTrackFullyCached
    val displayDurationMs: Long get() = playback.displayDurationMs
    val activeSourceKey: String? get() = playback.activeSourceKey
    fun setupTimings(): PlaybackSetupTimings = playback.setupTimings()
    fun handoffSnapshot(): HandoffSnapshot? = playback.handoffSnapshot()

    fun playNext() {
        if (playback.seekToNextInPlaybackOrder()) return
        if (hasNext) {
            playback.noteNextButton()
            playback.player.seekToNextMediaItem()
            playback.resumeAfterManualSkip()
        }
    }

    fun playPrevious() {
        if (playback.seekToPreviousInPlaybackOrder()) return
        if (hasPrevious) {
            playback.notePreviousButton()
            playback.player.seekToPreviousMediaItem()
            playback.resumeAfterManualSkip()
        }
    }

    /** Select an item by its visible position in the full playback-order queue. */
    fun skipToQueuePosition(position: Int): Boolean = playback.skipToQueuePosition(position)

    fun cacheSnapshot(): TransientCacheStatus = playback.cacheSnapshot()
    fun nextCacheSnapshot(): TransientCacheStatus = playback.nextCacheSnapshot()

    val repeatMode: Int get() = playback.player.repeatMode
    val shuffleEnabled: Boolean get() = playback.player.shuffleModeEnabled

    fun cycleRepeatMode() {
        playback.player.repeatMode = PlaybackModes.nextRepeat(playback.player.repeatMode)
    }

    fun toggleShuffle() {
        playback.player.shuffleModeEnabled = !playback.player.shuffleModeEnabled
    }

    val canSeekCurrent: Boolean
        get() = PlaybackSeekPolicy.canSeek(
            seekCommandAvailable = playback.player.isCommandAvailable(
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM),
            durationMs = playback.displayDurationMs,
        )

    fun seekToFraction(fraction: Float): Boolean {
        val player = playback.player
        val target = PlaybackSeekPolicy.seekTarget(
            seekCommandAvailable = player.isCommandAvailable(
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM),
            durationMs = playback.displayDurationMs,
            fraction = fraction,
        ) ?: return false
        playback.queueNavigation.clearPendingSeek()
        player.seekTo(target)
        return true
    }

    fun pause() = playback.pause()
    fun resume() = playback.resume()
    fun retryCurrent(): Boolean = playback.retryCurrent()

    /**
     * Explicit Stop forgets the queue checkpoint, the transient audio cache and the
     * Media3 cache index. Android Settings 'Force stop' does not.
     *
     * Returns a future that completes only after the deletion actually finished, so the
     * caller can order it before clearing the Keystore (ADR-0080). Sign-out relies on
     * that ordering: an account's audio must be gone before its key is destroyed.
     *
     * The deletion runs on the service IO lane, never on the main thread: the cache may
     * hold hundreds of megabytes.
     */
    fun stopPlaybackAndEraseData(): CompletableFuture<Unit> {
        pendingPositionSave?.let(handler::removeCallbacks)
        pendingPositionSave = null
        activeRevision = null
        layoutGeneration++
        layoutWritePending = false
        pendingLayoutRevision = null
        pendingLayoutWrite = null
        queueMutation = true
        try {
            // stop() releases the SimpleCache, so the directory and the Media3 index
            // rows can be reclaimed below without being recreated by an open instance.
            playback.stop()
        } finally { queueMutation = false }
        val done = CompletableFuture<Unit>()
        submitIo {
            try {
                store.clear()
                // SimpleCache keeps its index in databases/exoplayer_internal.db, which
                // deleting the directory does not touch. Release it through the Media3 API
                // so the rows for the previous account go too.
                TransientMediaCache.deleteCacheAndIndex(applicationContext)
                done.complete(Unit)
            } catch (failure: IOException) {
                // A failed deletion must stop sign-out, not be reported as success: the
                // caller keeps the vault and the user can retry.
                done.completeExceptionally(failure)
            } catch (failure: IllegalStateException) {
                // Media3 refuses to delete while another instance holds the cache.
                done.completeExceptionally(failure)
            }
        }
        return done
    }

    /** Stop without erasing data; used by the transport controls, not by sign-out. */
    fun stopPlayback() {
        pendingPositionSave?.let(handler::removeCallbacks)
        pendingPositionSave = null
        activeRevision = null
        layoutGeneration++
        layoutWritePending = false
        pendingLayoutRevision = null
        pendingLayoutWrite = null
        queueMutation = true
        try { playback.stop() } finally { queueMutation = false }
        submitIo {
            try { store.clear() } catch (_: Exception) { }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        savePosition(urgent = true)
        super.onTaskRemoved(rootIntent)
    }

    /**
     * Тестовый шов TEST-01: дождаться завершения исполнителя записи `io` после
     * `onDestroy` — он там останавливается (`io.shutdown()`), и после
     * `destroyed = true` новых задач не появляется. Поэтому терминация
     * исполнителя и есть момент «все записи завершены».
     *
     * Метод только ждёт и ничего не меняет: `io` он не останавливает. Вызов до
     * `onDestroy` запрещён явно (`check(destroyed)`), иначе шов мог бы выключить
     * сохранение очереди без всякого сигнала. Продакшен-код метод не вызывает,
     * main-поток не блокируется — блокируется только поток теста.
     */
    @VisibleForTesting
    fun awaitQueueWritesFinished(timeoutMs: Long): Boolean {
        check(destroyed) { "awaitQueueWritesFinished: только после onDestroy" }
        return io.awaitTermination(timeoutMs, TimeUnit.MILLISECONDS)
    }

    /**
     * Queue the latest position behind an in-flight layout write. The completion
     * callback cannot be used here: after onDestroy it sees `destroyed` and skips
     * the save, while awaiting only the IO executor does not deliver that callback.
     */
    private fun saveFinalPositionBeforeShutdown() {
        if (layoutWritePending) queueFinalPositionAfterLayout()
        else savePosition(urgent = true)
    }

    private fun queueFinalPositionAfterLayout() {
        val revision = pendingLayoutRevision
        val layoutWrite = pendingLayoutWrite
        val snapshot = revision?.let {
            playback.snapshotPosition(it, System.currentTimeMillis())
        }
        if (revision == null || layoutWrite == null || snapshot == null) return
        submitIo {
            val completed = try {
                layoutWrite.get()
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            } catch (_: Exception) {
                false
            }
            if (completed) {
                try { store.writePosition(snapshot) } catch (_: Exception) { }
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(periodicSave)
        pendingPositionSave?.let(handler::removeCallbacks)
        pendingPositionSave = null
        saveFinalPositionBeforeShutdown()
        playback.player.removeListener(persistenceListener)
        playback.onShuffleLayoutReady = null
        session.release()
        playback.close()
        destroyed = true
        io.shutdown() // Ordered flush; no blocking main-thread fsync.
        super.onDestroy()
    }

    companion object {
        const val ACTION_LOCAL_BIND = "app.enotone.android.action.LOCAL_PLAYBACK_BIND"
    }
}
