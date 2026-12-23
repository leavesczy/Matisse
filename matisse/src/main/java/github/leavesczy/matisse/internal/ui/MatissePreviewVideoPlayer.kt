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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import github.leavesczy.matisse.R
import github.leavesczy.matisse.internal.MatisseLog
import github.leavesczy.matisse.internal.logic.formatMediaDuration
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

private const val CONTROLS_AUTO_HIDE_MILLIS = 2000L
private const val PROGRESS_POLL_INTERVAL_MILLIS = 200L
private const val LIVE_SEEK_THROTTLE_MILLIS = 120L

/**
 * 使用 TextureView 而非 SurfaceView，使画面能跟随 Pager 翻页时的 graphicsLayer 缩放与透明度变化。
 * 轻触画面切换控制栏显隐，播放中无操作 3 秒后自动隐藏；支持播放/暂停与进度条拖动；
 * 播放完成或出错时回调 [onPlaybackEnded]，由调用方恢复为封面状态。
 * 宿主进入 onStop（界面不可见）时暂停正在播放的视频，回到 onStart 后自动继续；
 * 分屏等仍可见但失去焦点的场景不暂停。播放前申请音频焦点，失去焦点时暂停。
 */
@Composable
internal fun MatissePreviewVideoPlayer(
    modifier: Modifier,
    videoUri: Uri,
    onPlaybackEnded: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnPlaybackEnded by rememberUpdatedState(newValue = onPlaybackEnded)
    val playerState = remember(key1 = videoUri) {
        PreviewVideoPlayerState(
            context = context.applicationContext,
            videoUri = videoUri,
            onPlaybackEnded = {
                currentOnPlaybackEnded()
            }
        )
    }
    var controlsVisible by remember(key1 = videoUri) {
        mutableStateOf(value = true)
    }
    var interactionVersion by remember(key1 = videoUri) {
        mutableIntStateOf(value = 0)
    }
    LaunchedEffect(key1 = playerState.isPaused) {
        if (playerState.isPaused) {
            controlsVisible = true
        }
    }
    LaunchedEffect(
        key1 = controlsVisible,
        key2 = playerState.isPaused,
        key3 = interactionVersion
    ) {
        if (controlsVisible && !playerState.isPaused && !playerState.isSeeking) {
            delay(timeMillis = CONTROLS_AUTO_HIDE_MILLIS)
            controlsVisible = false
        }
    }
    DisposableEffect(key1 = lifecycleOwner, key2 = playerState) {
        val lifecycleObserver = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                playerState.onHostStart()
            }

            override fun onStop(owner: LifecycleOwner) {
                playerState.onHostStop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer = lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer = lifecycleObserver)
        }
    }
    Box(
        modifier = modifier
            .clickableNoRipple {
                controlsVisible = !controlsVisible
                if (controlsVisible) {
                    interactionVersion += 1
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val videoAspectRatio = playerState.videoAspectRatio
        AndroidView(
            modifier = Modifier
                .then(
                    other = if (videoAspectRatio > 0f) {
                        Modifier
                            .aspectRatio(ratio = videoAspectRatio)
                    } else {
                        Modifier
                            .fillMaxSize()
                    }
                )
                // 首帧渲染前保持透明，让下层封面继续可见，避免黑屏闪烁
                .alpha(alpha = if (playerState.isFirstFrameRendered) 1f else 0f),
            factory = { viewContext ->
                TextureView(viewContext).apply {
                    surfaceTextureListener = playerState
                }
            },
            onRelease = { textureView ->
                textureView.surfaceTextureListener = null
                playerState.release()
            }
        )
        AnimatedVisibility(
            modifier = Modifier
                .fillMaxSize(),
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            VideoPlayerControlsOverlay(
                isPaused = playerState.isPaused,
                durationMillis = playerState.durationMillis,
                currentPositionMillisProvider = {
                    playerState.displayedPositionMillis
                },
                onTogglePlayback = {
                    playerState.togglePlayback()
                    interactionVersion += 1
                },
                onSeekChange = { positionMillis ->
                    playerState.onSeekChange(positionMillis = positionMillis)
                    interactionVersion += 1
                },
                onSeekFinished = {
                    playerState.onSeekFinished()
                    interactionVersion += 1
                }
            )
        }
    }
}

@Composable
private fun VideoPlayerControlsOverlay(
    isPaused: Boolean,
    durationMillis: Long,
    currentPositionMillisProvider: () -> Long,
    onTogglePlayback: () -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekFinished: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        val iconColor = colorResource(id = R.color.matisse_media_video_icon_color)
        Box(
            modifier = Modifier
                .align(alignment = Alignment.Center)
                .size(size = 54.dp)
                .clip(shape = CircleShape)
                .background(color = colorResource(id = R.color.matisse_media_video_icon_background_color))
                .clickable(onClick = onTogglePlayback),
            contentAlignment = Alignment.Center
        ) {
            if (isPaused) {
                Icon(
                    modifier = Modifier
                        .size(size = 30.dp),
                    painter = painterResource(id = R.drawable.ic_matisse_play_arrow),
                    tint = iconColor,
                    contentDescription = null
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(space = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(width = 4.dp)
                            .height(height = 16.dp)
                            .clip(shape = RoundedCornerShape(size = 2.dp))
                            .background(color = iconColor)
                    )
                    Box(
                        modifier = Modifier
                            .width(width = 4.dp)
                            .height(height = 16.dp)
                            .clip(shape = RoundedCornerShape(size = 2.dp))
                            .background(color = iconColor)
                    )
                }
            }
        }
        if (durationMillis > 0L) {
            VideoPlayerProgressBar(
                modifier = Modifier
                    .align(alignment = Alignment.BottomCenter),
                durationMillis = durationMillis,
                currentPositionMillisProvider = currentPositionMillisProvider,
                onSeekChange = onSeekChange,
                onSeekFinished = onSeekFinished
            )
        }
    }
}

@Composable
private fun VideoPlayerProgressBar(
    modifier: Modifier,
    durationMillis: Long,
    currentPositionMillisProvider: () -> Long,
    onSeekChange: (Long) -> Unit,
    onSeekFinished: () -> Unit
) {
    val currentPositionMillis = currentPositionMillisProvider()
    val scrimColor = colorResource(id = R.color.matisse_preview_video_controls_scrim_color)
    val timeTextColor = colorResource(id = R.color.matisse_preview_video_time_text_color)
    val thumbColor = colorResource(id = R.color.matisse_preview_video_slider_thumb_color)
    val activeTrackColor =
        colorResource(id = R.color.matisse_preview_video_slider_active_track_color)
    val inactiveTrackColor =
        colorResource(id = R.color.matisse_preview_video_slider_inactive_track_color)
    val scrimBrush = remember(key1 = scrimColor) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                scrimColor
            )
        )
    }
    val timeTextStyle = remember {
        TextStyle(fontFeatureSettings = "tnum")
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(brush = scrimBrush)
            .clickableNoRipple {
                // 拦截控制条内部空白区域点击，避免误触隐藏控制栏
            }
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(space = 10.dp)
    ) {
        Text(
            text = formatMediaDuration(durationMillis = currentPositionMillis) ?: "00:00",
            color = timeTextColor,
            fontSize = 14.sp,
            style = timeTextStyle
        )
        val sliderState = remember(key1 = durationMillis) {
            SliderState(
                currentPositionMillis.toFloat(),
                0,
                0f..durationMillis.toFloat()
            )
        }
        LaunchedEffect(key1 = currentPositionMillis) {
            if (!sliderState.isDragging) {
                sliderState.value = currentPositionMillis.toFloat()
            }
        }
        val thumbSize by animateDpAsState(
            targetValue = if (sliderState.isDragging) 16.dp else 12.dp,
            label = "VideoSliderThumbSize"
        )
        val trackHeight by animateDpAsState(
            targetValue = if (sliderState.isDragging) 4.dp else 3.dp,
            label = "VideoSliderTrackHeight"
        )
        Slider(
            state = sliderState,
            onValueChange = { value ->
                sliderState.value = value
                onSeekChange(value.toLong())
            },
            onValueChangeFinished = onSeekFinished,
            modifier = Modifier
                .weight(weight = 1f),
            thumb = {
                Box(
                    modifier = Modifier
                        .size(size = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Spacer(
                        modifier = Modifier
                            .size(size = thumbSize)
                            .clip(shape = CircleShape)
                            .background(color = thumbColor)
                    )
                }
            },
            track = { state ->
                val fraction = (state.value / durationMillis.toFloat()
                    .coerceAtLeast(minimumValue = 1f))
                    .coerceIn(minimumValue = 0f, maximumValue = 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height = trackHeight)
                        .clip(shape = CircleShape)
                        .background(color = inactiveTrackColor)
                ) {
                    if (fraction > 0f) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth(fraction = fraction)
                                .fillMaxHeight()
                                .clip(shape = CircleShape)
                                .background(color = activeTrackColor)
                        )
                    }
                }
            }
        )
        Text(
            text = formatMediaDuration(durationMillis = durationMillis) ?: "00:00",
            color = timeTextColor.copy(alpha = timeTextColor.alpha * 0.8f),
            fontSize = 14.sp,
            style = timeTextStyle
        )
    }
}

@Stable
private class PreviewVideoPlayerState(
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
            durationMillis = player.duration.toLong().coerceAtLeast(minimumValue = 0L)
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
                    } catch (throwable: Throwable) {
                        MatisseLog.e(throwable = throwable)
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
                            } catch (throwable: Throwable) {
                                if (throwable is CancellationException) {
                                    throw throwable
                                }
                                MatisseLog.e(throwable = throwable)
                                onPlaybackEnded()
                            }
                        }
                    }
                }
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) {
                    throw throwable
                }
                MatisseLog.e(throwable = throwable)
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
        if (player.isPlaying) {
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
        if (isPrepared && (player.isPlaying || wasPlayingBeforeSeek)) {
            wasPlayingBeforeSeek = false
            pause()
            resumeWhenHostStarted = true
        }
    }

    fun onSeekChange(positionMillis: Long) {
        val player = mediaPlayer
        if (!isSeeking) {
            isSeeking = true
            if (isPrepared && player != null && player.isPlaying) {
                wasPlayingBeforeSeek = true
                player.pause()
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
                player.start()
                startProgressPolling()
            } else {
                resumeWhenHostStarted = true
            }
        }
    }

    private fun seekPlayer(player: MediaPlayer, positionMillis: Long, exact: Boolean) {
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
        player.start()
        isPaused = false
        startProgressPolling()
    }

    private fun pause() {
        val player = mediaPlayer ?: return
        if (isPrepared && player.isPlaying) {
            player.pause()
            isPaused = true
            stopProgressPolling()
        }
    }

    private fun startProgressPolling() {
        stopProgressPolling()
        progressJob = playerScope.launch {
            while (isActive) {
                val player = mediaPlayer
                if (isPrepared && player != null && !isSeeking && player.isPlaying) {
                    currentPositionMillis = player.currentPosition
                        .toLong()
                        .coerceIn(minimumValue = 0L, maximumValue = durationMillis)
                }
                delay(timeMillis = PROGRESS_POLL_INTERVAL_MILLIS)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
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
