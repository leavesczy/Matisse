package github.leavesczy.matisse.internal.ui

import android.net.Uri
import android.view.TextureView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import github.leavesczy.matisse.R
import github.leavesczy.matisse.internal.logic.formatMediaDuration
import kotlinx.coroutines.delay

private const val CONTROLS_AUTO_HIDE_MILLIS = 2500L

/**
 * 使用 TextureView 而非 SurfaceView，使画面能跟随 Pager 翻页时的 graphicsLayer 缩放与透明度变化。
 * 宿主进入 onStop（界面不可见）时暂停并在 onStart 恢复；分屏等仍可见但失去焦点的场景不暂停。
 * 播放前申请音频焦点，失去焦点时暂停；播放完成或出错时回调 [onPlaybackEnded]。
 */
@Composable
internal fun MatisseVideoPlayer(
    modifier: Modifier,
    videoUri: Uri,
    onPlaybackEnded: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnPlaybackEnded by rememberUpdatedState(newValue = onPlaybackEnded)
    val playerState = remember(key1 = videoUri) {
        MatisseVideoPlayerState(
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
        controlsVisible,
        playerState.isPaused,
        playerState.isSeeking,
        interactionVersion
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
        val currentPositionMillisProvider = remember(key1 = playerState) {
            {
                playerState.displayedPositionMillis
            }
        }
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
                currentPositionMillisProvider = currentPositionMillisProvider,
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
        val toggleContentDescription = stringResource(
            id = if (isPaused) {
                R.string.matisse_content_description_play_video
            } else {
                R.string.matisse_content_description_pause_video
            }
        )
        Box(
            modifier = Modifier
                .align(alignment = Alignment.Center)
                .size(size = 56.dp)
                .clip(shape = CircleShape)
                .background(color = colorResource(id = R.color.matisse_media_video_icon_background_color))
                .border(
                    width = 1.dp,
                    color = colorResource(id = R.color.matisse_video_player_controls_border_color),
                    shape = CircleShape
                )
                .semantics {
                    role = Role.Button
                    contentDescription = toggleContentDescription
                }
                .clickable(onClick = onTogglePlayback),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isPaused,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(durationMillis = 150)) + scaleIn(
                        initialScale = 0.85f,
                        animationSpec = tween(durationMillis = 150)
                    )).togetherWith(
                        exit = fadeOut(animationSpec = tween(durationMillis = 120)) + scaleOut(
                            targetScale = 0.85f,
                            animationSpec = tween(durationMillis = 120)
                        )
                    )
                },
                label = "VideoPlayPauseIcon"
            ) { paused ->
                Icon(
                    modifier = Modifier
                        .fillMaxSize(fraction = 0.58f),
                    painter = painterResource(
                        id = if (paused) {
                            R.drawable.ic_matisse_play_arrow
                        } else {
                            R.drawable.ic_matisse_pause
                        }
                    ),
                    tint = iconColor,
                    contentDescription = null
                )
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
    val controlsBackgroundColor =
        colorResource(id = R.color.matisse_video_player_controls_background_color)
    val controlsBorderColor =
        colorResource(id = R.color.matisse_video_player_controls_border_color)
    val timeTextColor = colorResource(id = R.color.matisse_video_player_time_text_color)
    val thumbColor = colorResource(id = R.color.matisse_video_player_progress_thumb_color)
    val activeTrackColor =
        colorResource(id = R.color.matisse_video_player_progress_active_color)
    val inactiveTrackColor =
        colorResource(id = R.color.matisse_video_player_progress_inactive_color)
    val timeTextStyle = remember {
        TextStyle(
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.Medium
        )
    }
    val durationFormatted = remember(key1 = durationMillis) {
        formatMediaDuration(durationMillis = durationMillis) ?: "00:00"
    }
    var isDragging by remember(key1 = durationMillis) {
        mutableStateOf(value = false)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                insets = WindowInsets.safeDrawing.only(sides = WindowInsetsSides.Horizontal)
            )
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f)
        ) {
            VideoSeekTimeBubble(
                modifier = Modifier
                    .padding(bottom = 10.dp),
                backgroundColor = controlsBackgroundColor,
                borderColor = controlsBorderColor,
                timeTextColor = timeTextColor,
                timeTextStyle = timeTextStyle,
                durationFormatted = durationFormatted,
                currentPositionMillisProvider = currentPositionMillisProvider
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height = 42.dp)
                .clip(shape = CircleShape)
                .background(color = controlsBackgroundColor)
                .border(
                    width = 0.5.dp,
                    color = controlsBorderColor,
                    shape = CircleShape
                )
                .pointerInput(key1 = Unit) {
                    // 拦截胶囊内时间文字与边距区域的点击和水平拖动，避免误触隐藏控制栏或触发 Pager 翻页
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) {
                                break
                            }
                        }
                    }
                }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space = 8.dp)
        ) {
            VideoPlayerPositionText(
                positionMillisProvider = currentPositionMillisProvider,
                color = timeTextColor,
                style = timeTextStyle
            )
            VideoSeekBar(
                modifier = Modifier
                    .weight(weight = 1f)
                    .fillMaxHeight(),
                durationMillis = durationMillis,
                isDragging = isDragging,
                currentPositionMillisProvider = currentPositionMillisProvider,
                thumbColor = thumbColor,
                activeTrackColor = activeTrackColor,
                inactiveTrackColor = inactiveTrackColor,
                onDragStateChange = { dragging ->
                    isDragging = dragging
                },
                onSeekChange = onSeekChange,
                onSeekFinished = onSeekFinished
            )
            Text(
                text = durationFormatted,
                color = timeTextColor.copy(alpha = timeTextColor.alpha * 0.7f),
                fontSize = 12.sp,
                style = timeTextStyle
            )
        }
    }
}

@Composable
private fun VideoSeekTimeBubble(
    modifier: Modifier,
    backgroundColor: Color,
    borderColor: Color,
    timeTextColor: Color,
    timeTextStyle: TextStyle,
    durationFormatted: String,
    currentPositionMillisProvider: () -> Long
) {
    Row(
        modifier = modifier
            .clip(shape = CircleShape)
            .background(color = backgroundColor)
            .border(
                width = 0.5.dp,
                color = borderColor,
                shape = CircleShape
            )
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formatMediaDuration(durationMillis = currentPositionMillisProvider()) ?: "00:00",
            color = timeTextColor,
            fontSize = 13.sp,
            style = timeTextStyle
        )
        Text(
            text = " / $durationFormatted",
            color = timeTextColor.copy(alpha = timeTextColor.alpha * 0.65f),
            fontSize = 13.sp,
            style = timeTextStyle
        )
    }
}

@Composable
private fun VideoSeekBar(
    modifier: Modifier,
    durationMillis: Long,
    isDragging: Boolean,
    currentPositionMillisProvider: () -> Long,
    thumbColor: Color,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    onDragStateChange: (Boolean) -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekFinished: () -> Unit
) {
    val currentOnDragStateChange by rememberUpdatedState(newValue = onDragStateChange)
    val currentOnSeekChange by rememberUpdatedState(newValue = onSeekChange)
    val currentOnSeekFinished by rememberUpdatedState(newValue = onSeekFinished)
    val maxThumbRadius = 7.dp
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 4.dp else 2.5.dp,
        label = "VideoSeekTrackHeight"
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) maxThumbRadius else 5.dp,
        label = "VideoSeekThumbRadius"
    )
    val haloRadius by animateDpAsState(
        targetValue = if (isDragging) 11.dp else 0.dp,
        label = "VideoSeekHaloRadius"
    )
    Canvas(
        modifier = modifier
            .semantics {
                val position = currentPositionMillisProvider().toFloat()
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = position.coerceIn(
                        minimumValue = 0f,
                        maximumValue = durationMillis.toFloat()
                    ),
                    range = 0f..durationMillis.toFloat()
                )
            }
            .pointerInput(key1 = durationMillis) {
                val horizontalInset = maxThumbRadius.toPx()
                fun positionForX(x: Float): Long {
                    val trackWidth = (size.width - horizontalInset * 2f).coerceAtLeast(
                        minimumValue = 1f
                    )
                    val fraction = ((x - horizontalInset) / trackWidth).coerceIn(
                        minimumValue = 0f,
                        maximumValue = 1f
                    )
                    return (fraction * durationMillis).toLong()
                }
                awaitEachGesture {
                    // 在 Initial 阶段优先消费按下与拖动，避免外层 HorizontalPager 在 Main 阶段抢占水平滑动
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    down.consume()
                    currentOnDragStateChange(true)
                    currentOnSeekChange(positionForX(x = down.position.x))
                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) {
                                break
                            }
                            currentOnSeekChange(positionForX(x = change.position.x))
                        }
                    } finally {
                        currentOnDragStateChange(false)
                        currentOnSeekFinished()
                    }
                }
            }
    ) {
        val horizontalInset = maxThumbRadius.toPx()
        val trackStart = horizontalInset
        val trackEnd = (size.width - horizontalInset).coerceAtLeast(minimumValue = trackStart)
        val trackWidth = trackEnd - trackStart
        val centerY = size.height / 2f
        val strokeWidth = trackHeight.toPx()
        val fraction = (currentPositionMillisProvider().toFloat() / durationMillis.toFloat()
            .coerceAtLeast(minimumValue = 1f))
            .coerceIn(minimumValue = 0f, maximumValue = 1f)
        val activeEnd = trackStart + trackWidth * fraction

        drawLine(
            color = inactiveTrackColor,
            start = Offset(x = trackStart, y = centerY),
            end = Offset(x = trackEnd, y = centerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        if (fraction > 0f) {
            drawLine(
                color = activeTrackColor,
                start = Offset(x = trackStart, y = centerY),
                end = Offset(x = activeEnd, y = centerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        val haloRadiusPx = haloRadius.toPx()
        if (haloRadiusPx > 0f) {
            drawCircle(
                color = thumbColor.copy(alpha = 0.24f),
                radius = haloRadiusPx,
                center = Offset(x = activeEnd, y = centerY)
            )
        }
        val thumbRadiusPx = thumbRadius.toPx()
        drawCircle(
            color = Color.Black.copy(alpha = 0.25f),
            radius = thumbRadiusPx + 0.5.dp.toPx(),
            center = Offset(x = activeEnd, y = centerY + 1.dp.toPx())
        )
        drawCircle(
            color = thumbColor,
            radius = thumbRadiusPx,
            center = Offset(x = activeEnd, y = centerY)
        )
    }
}

@Composable
private fun VideoPlayerPositionText(
    positionMillisProvider: () -> Long,
    color: Color,
    style: TextStyle
) {
    Text(
        text = formatMediaDuration(durationMillis = positionMillisProvider()) ?: "00:00",
        color = color,
        fontSize = 12.sp,
        style = style
    )
}
