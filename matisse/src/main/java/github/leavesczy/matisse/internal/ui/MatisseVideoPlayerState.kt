package github.leavesczy.matisse.internal.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import github.leavesczy.matisse.internal.MatisseLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PROGRESS_POLL_INTERVAL_MILLIS = 200L
private const val LIVE_SEEK_THROTTLE_MILLIS = 120L

@Stable
internal class MatisseVideoPlayerState(
    private val context: Context,
    private val videoUri: Uri,
    private val onPlaybackEnded: () -> Unit
) : TextureView.SurfaceTextureListener {

    var videoAspectRatio by mutableFloatStateOf(value = 0f)
        private set

    var isFirstFrameRendered by mutableStateOf(value = false)
        private set

    var isPaused by mutableStateOf(value = false)
        private set

    var durationMillis by mutableLongStateOf(value = 0L)
        private set

    var isSeeking by mutableStateOf(value = false)
        private set

    private var currentPositionMillis by mutableLongStateOf(value = 0L)

    private var seekPreviewMillis by mutableLongStateOf(value = 0L)

    val displayedPositionMillis: Long
        get() = if (isSeeking) seekPreviewMillis else currentPositionMillis

    private val audioManager = context.getSystemService(AudioManager::class.java)

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
        .build()

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            pause()
        }
    }

    /** API 26+ 为 AudioFocusRequest；以 Any 持有避免低版本加载该类。 */
    private var audioFocusRequest: Any? = null

    private val playerScope = CoroutineScope(context = SupervisorJob() + Dispatchers.Main.immediate)

    private var prepareJob: Job? = null

    private var progressJob: Job? = null

    private var mediaPlayer: MediaPlayer? = null

    private var surface: Surface? = null

    private var isPrepared = false

    private var isHostStarted = false

    private var resumeWhenHostStarted = false

    private var wasPlayingBeforeSeek = false

    private var lastLiveSeekElapsedRealtime = 0L

    private var isReleased = false

    override fun onSurfaceTextureAvailable(
        surfaceTexture: SurfaceTexture,
        width: Int,
        height: Int
    ) {
        if (mediaPlayer != null || isReleased) {
            return
        }
        val playerSurface = Surface(surfaceTexture)
        surface = playerSurface
        val player = MediaPlayer()
        mediaPlayer = player
        player.setAudioAttributes(audioAttributes)
        player.setSurface(playerSurface)
        player.setOnPreparedListener {
            isPrepared = true
            durationMillis = runPlayerAction(defaultValue = 0L) {
                player.duration.toLong().coerceAtLeast(minimumValue = 0L)
            }
            if (isHostStarted) {
                start()
            } else {
                resumeWhenHostStarted = true
            }
        }
        player.setOnVideoSizeChangedListener { _, videoWidth, videoHeight ->
            if (videoWidth > 0 && videoHeight > 0) {
                videoAspectRatio = videoWidth.toFloat() / videoHeight
            }
        }
        player.setOnInfoListener { _, what, _ ->
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                isFirstFrameRendered = true
            }
            false
        }
        player.setOnCompletionListener {
            stopProgressPolling()
            onPlaybackEnded()
        }
        player.setOnErrorListener { _, _, _ ->
            stopProgressPolling()
            onPlaybackEnded()
            true
        }
        // 在 IO 打开 FD；setDataSource(FileDescriptor) 返回后即可 close，播放器会复制该描述符
        prepareJob = playerScope.launch {
            try {
                withContext(context = Dispatchers.IO) {
                    val openedDescriptor = try {
                        context.contentResolver.openFileDescriptor(videoUri, "r")
                    } catch (exception: Exception) {
                        MatisseLog.e(throwable = exception)
                        null
                    }
                    openedDescriptor.use { fileDescriptor ->
                        withContext(context = Dispatchers.Main.immediate) {
                            if (isReleased || mediaPlayer !== player) {
                                return@withContext
                            }
                            if (fileDescriptor == null) {
                                onPlaybackEnded()
                                return@withContext
                            }
                            try {
                                player.setDataSource(fileDescriptor.fileDescriptor)
                                if (isReleased || mediaPlayer !== player) {
                                    return@withContext
                                }
                                player.prepareAsync()
                            } catch (cancellationException: CancellationException) {
                                throw cancellationException
                            } catch (exception: Exception) {
                                MatisseLog.e(throwable = exception)
                                onPlaybackEnded()
                            }
                        }
                    }
                }
            } catch (cancellationException: CancellationException) {
                throw cancellationException
            } catch (exception: Exception) {
                MatisseLog.e(throwable = exception)
                onPlaybackEnded()
            }
        }
    }

    override fun onSurfaceTextureSizeChanged(
        surfaceTexture: SurfaceTexture,
        width: Int,
        height: Int
    ) = Unit

    override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
        release()
        onPlaybackEnded()
        return true
    }

    override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit

    fun togglePlayback() {
        val player = mediaPlayer ?: return
        if (!isPrepared) {
            return
        }
        if (isPlayerPlaying(player = player)) {
            pause()
        } else {
            start()
        }
    }

    fun onHostStart() {
        isHostStarted = true
        if (resumeWhenHostStarted) {
            resumeWhenHostStarted = false
            start()
        }
    }

    fun onHostStop() {
        isHostStarted = false
        val player = mediaPlayer ?: return
        if (isPrepared && (isPlayerPlaying(player = player) || wasPlayingBeforeSeek)) {
            wasPlayingBeforeSeek = false
            isSeeking = false
            pause()
            resumeWhenHostStarted = true
        }
    }

    fun onSeekChange(positionMillis: Long) {
        val player = mediaPlayer
        if (!isSeeking) {
            isSeeking = true
            if (isPrepared && player != null && isPlayerPlaying(player = player)) {
                wasPlayingBeforeSeek = true
                runPlayerAction {
                    player.pause()
                }
                stopProgressPolling()
            } else {
                wasPlayingBeforeSeek = false
            }
        }
        val clamped = positionMillis.coerceIn(minimumValue = 0L, maximumValue = durationMillis)
        seekPreviewMillis = clamped
        if (isPrepared && player != null) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastLiveSeekElapsedRealtime >= LIVE_SEEK_THROTTLE_MILLIS) {
                lastLiveSeekElapsedRealtime = now
                seekPlayer(player = player, positionMillis = clamped, exact = false)
            }
        }
    }

    fun onSeekFinished() {
        if (!isSeeking) {
            return
        }
        val player = mediaPlayer
        if (!isPrepared || player == null) {
            isSeeking = false
            wasPlayingBeforeSeek = false
            return
        }
        val target = seekPreviewMillis
        currentPositionMillis = target
        seekPlayer(player = player, positionMillis = target, exact = true)
        isSeeking = false
        if (wasPlayingBeforeSeek) {
            wasPlayingBeforeSeek = false
            if (isHostStarted && !isPaused) {
                start()
            } else if (!isHostStarted) {
                resumeWhenHostStarted = true
            }
        }
    }

    private fun seekPlayer(player: MediaPlayer, positionMillis: Long, exact: Boolean) {
        runPlayerAction {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mode = if (exact) {
                    MediaPlayer.SEEK_CLOSEST
                } else {
                    MediaPlayer.SEEK_PREVIOUS_SYNC
                }
                player.seekTo(positionMillis, mode)
            } else {
                player.seekTo(positionMillis.toInt())
            }
        }
    }

    fun release() {
        if (isReleased) {
            return
        }
        isReleased = true
        stopProgressPolling()
        prepareJob?.cancel()
        prepareJob = null
        mediaPlayer?.let {
            it.setOnPreparedListener(null)
            it.setOnVideoSizeChangedListener(null)
            it.setOnInfoListener(null)
            it.setOnCompletionListener(null)
            it.setOnErrorListener(null)
            it.release()
        }
        mediaPlayer = null
        surface?.release()
        surface = null
        isPrepared = false
        resumeWhenHostStarted = false
        wasPlayingBeforeSeek = false
        isSeeking = false
        abandonAudioFocus()
        playerScope.cancel()
    }

    private fun start() {
        val player = mediaPlayer ?: return
        if (!isPrepared) {
            return
        }
        // 例如通话中拿不到焦点：保持暂停并显示播放图标，由用户稍后再点
        if (!requestAudioFocus()) {
            isPaused = true
            return
        }
        val started = runPlayerAction(defaultValue = false) {
            player.start()
            true
        }
        if (started) {
            isPaused = false
            startProgressPolling()
        }
    }

    private fun pause() {
        val player = mediaPlayer ?: return
        if (!isPrepared) {
            return
        }
        wasPlayingBeforeSeek = false
        if (isPlayerPlaying(player = player)) {
            runPlayerAction {
                player.pause()
            }
        }
        isPaused = true
        stopProgressPolling()
    }

    private fun startProgressPolling() {
        stopProgressPolling()
        progressJob = playerScope.launch {
            while (isActive) {
                val player = mediaPlayer
                if (isPrepared && player != null && !isSeeking && isPlayerPlaying(player = player)) {
                    val position = runPlayerAction(defaultValue = currentPositionMillis) {
                        player.currentPosition
                            .toLong()
                            .coerceIn(minimumValue = 0L, maximumValue = durationMillis)
                    }
                    currentPositionMillis = position
                }
                delay(timeMillis = PROGRESS_POLL_INTERVAL_MILLIS)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun isPlayerPlaying(player: MediaPlayer): Boolean {
        return runPlayerAction(defaultValue = false) {
            player.isPlaying
        }
    }

    private inline fun runPlayerAction(action: () -> Unit) {
        try {
            action()
        } catch (exception: IllegalStateException) {
            MatisseLog.e(throwable = exception)
        }
    }

    private inline fun <T> runPlayerAction(defaultValue: T, action: () -> T): T {
        return try {
            action()
        } catch (exception: IllegalStateException) {
            MatisseLog.e(throwable = exception)
            defaultValue
        }
    }

    private fun requestAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = (audioFocusRequest as? AudioFocusRequest) ?: AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(audioAttributes)
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
                .also {
                    audioFocusRequest = it
                }
            manager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = audioFocusRequest as? AudioFocusRequest ?: return
            manager.abandonAudioFocusRequest(request)
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(audioFocusChangeListener)
        }
    }

}
