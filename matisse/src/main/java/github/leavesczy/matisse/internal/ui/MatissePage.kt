package github.leavesczy.matisse.internal.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import github.leavesczy.matisse.ImageEngine
import github.leavesczy.matisse.MediaResource
import github.leavesczy.matisse.R
import github.leavesczy.matisse.internal.logic.MatisseBottomBarViewState
import github.leavesczy.matisse.internal.logic.MatisseMediaItem
import github.leavesczy.matisse.internal.logic.MatisseMediaSelectionState
import github.leavesczy.matisse.internal.logic.MatissePageViewState
import github.leavesczy.matisse.internal.logic.MatissePlaceholderState

@Composable
internal fun MatissePage(
    pageViewState: MatissePageViewState,
    galleryItems: MatisseGalleryItems,
    bottomBarViewState: MatisseBottomBarViewState,
    onCaptureClick: () -> Unit,
    onConfirmClick: () -> Unit,
    onReturnOnTapMediaClick: (mediaResource: MediaResource) -> Unit
) {
    var bucketMenuExpanded by remember {
        mutableStateOf(value = false)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        MatisseTopBar(
            modifier = Modifier,
            selectedBucketId = pageViewState.selectedBucket.bucketId,
            selectedBucketName = pageViewState.selectedBucket.bucketName,
            bucketMenuExpanded = bucketMenuExpanded,
            onToggleBucketMenu = {
                if (!bucketMenuExpanded) {
                    pageViewState.onBucketMenuOpen()
                }
                bucketMenuExpanded = !bucketMenuExpanded
            }
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(weight = 1f)
        ) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize(),
                containerColor = colorResource(id = R.color.matisse_main_page_background_color),
                contentWindowInsets = WindowInsets(),
                bottomBar = {
                    if (pageViewState.matisse.returnOnTap) {
                        NavigationBarSpacer()
                    } else {
                        MatisseBottomBar(
                            modifier = Modifier,
                            bottomBarViewState = bottomBarViewState,
                            onConfirmClick = onConfirmClick
                        )
                    }
                }
            ) { innerPadding ->
                MatissePageContent(
                    modifier = Modifier
                        .padding(paddingValues = innerPadding)
                        .fillMaxSize(),
                    pageViewState = pageViewState,
                    galleryItems = galleryItems,
                    onCaptureClick = onCaptureClick,
                    onReturnOnTapMediaClick = onReturnOnTapMediaClick
                )
            }
            MatisseBucketPanel(
                modifier = Modifier
                    .fillMaxSize(),
                expanded = bucketMenuExpanded,
                selectedBucketId = pageViewState.selectedBucket.bucketId,
                mediaBuckets = pageViewState.mediaBuckets,
                isMediaBucketsLoading = pageViewState.isMediaBucketsLoading,
                imageEngine = pageViewState.matisse.imageEngine,
                onBucketClick = { bucketId ->
                    bucketMenuExpanded = false
                    pageViewState.onBucketClick(bucketId)
                },
                onDismissRequest = {
                    bucketMenuExpanded = false
                }
            )
        }
    }
}

@Composable
private fun MatissePageContent(
    modifier: Modifier,
    pageViewState: MatissePageViewState,
    galleryItems: MatisseGalleryItems,
    onCaptureClick: () -> Unit,
    onReturnOnTapMediaClick: (mediaResource: MediaResource) -> Unit
) {
    Box(
        modifier = modifier
            .windowInsetsPadding(
                insets = WindowInsets.safeDrawing.only(sides = WindowInsetsSides.Horizontal)
            )
    ) {
        val showMediaGrid =
            pageViewState.placeholderState is MatissePlaceholderState.Granted ||
                    pageViewState.selectedBucket.supportsCapture
        if (showMediaGrid) {
            MediaGrid(
                modifier = Modifier
                    .fillMaxSize(),
                pageViewState = pageViewState,
                galleryItems = galleryItems,
                onCaptureClick = onCaptureClick,
                onReturnOnTapMediaClick = onReturnOnTapMediaClick
            )
        } else if (pageViewState.placeholderState is MatissePlaceholderState.NoPermission) {
            MatisseNoPermissionPlaceholder(
                modifier = Modifier
                    .align(alignment = Alignment.Center),
                includesImage = pageViewState.matisse.mediaType.includesImage,
                includesVideo = pageViewState.matisse.mediaType.includesVideo
            )
        }
    }
}

@Composable
private fun NavigationBarSpacer() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = colorResource(id = R.color.matisse_navigation_bar_background_color))
            .navigationBarsPadding()
    )
}

@Composable
private fun MediaGrid(
    modifier: Modifier,
    pageViewState: MatissePageViewState,
    galleryItems: MatisseGalleryItems,
    onCaptureClick: () -> Unit,
    onReturnOnTapMediaClick: (mediaResource: MediaResource) -> Unit
) {
    val lazyGridState = rememberLazyGridState()
    val refreshLoadState = galleryItems.pagingItems.loadState.refresh
    val capturedMediaItems = galleryItems.capturedMediaItems
    LaunchedEffect(key1 = pageViewState.selectedBucket.bucketId) {
        lazyGridState.scrollToItem(index = 0)
    }
    LaunchedEffect(key1 = capturedMediaItems.firstOrNull()?.mediaId) {
        if (capturedMediaItems.isNotEmpty()) {
            lazyGridState.animateScrollToItem(index = 0)
        }
    }
    val gridSpacing = 1.dp
    val hasCaptureItem = pageViewState.selectedBucket.supportsCapture
    Box(modifier = modifier) {
        LazyVerticalGrid(
            modifier = Modifier
                .fillMaxSize(),
            state = lazyGridState,
            columns = GridCells.Fixed(count = pageViewState.matisse.gridColumns),
            horizontalArrangement = Arrangement.spacedBy(space = gridSpacing),
            verticalArrangement = Arrangement.spacedBy(space = gridSpacing),
            contentPadding = PaddingValues(
                start = gridSpacing,
                end = gridSpacing,
                bottom = 20.dp
            )
        ) {
            if (hasCaptureItem) {
                item(
                    key = "CaptureItem",
                    contentType = "CaptureItem"
                ) {
                    CaptureItem(
                        modifier = Modifier
                            .matisseAnimateItem(lazyGridItemScope = this),
                        onCaptureClick = onCaptureClick
                    )
                }
            }
            items(
                count = galleryItems.itemCount,
                key = galleryItems::keyAt,
                contentType = {
                    "MediaItem"
                }
            ) { index ->
                val mediaItem = galleryItems[index] ?: return@items
                MediaGridItem(
                    lazyGridItemScope = this,
                    pageViewState = pageViewState,
                    mediaItem = mediaItem,
                    galleryIndex = index,
                    onReturnOnTapMediaClick = onReturnOnTapMediaClick
                )
            }
        }
        val galleryEmpty = galleryItems.itemCount == 0
        val placeholderState = pageViewState.placeholderState
        val showNoPermission =
            placeholderState is MatissePlaceholderState.NoPermission && galleryEmpty
        val showGrantedOverlay = placeholderState is MatissePlaceholderState.Granted && galleryEmpty
        // 叠在整页居中，会盖住拍照格，而不是排在其下方
        if (showNoPermission || showGrantedOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    showNoPermission -> {
                        MatisseNoPermissionPlaceholder(
                            modifier = Modifier,
                            includesImage = pageViewState.matisse.mediaType.includesImage,
                            includesVideo = pageViewState.matisse.mediaType.includesVideo
                        )
                    }

                    refreshLoadState is LoadState.Error -> {
                        MatisseLoadErrorPlaceholder(
                            modifier = Modifier,
                            onRetry = galleryItems.pagingItems::retry
                        )
                    }

                    refreshLoadState is LoadState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(size = 42.dp),
                            strokeWidth = 3.dp,
                            color = colorResource(id = R.color.matisse_loading_indicator_color),
                            trackColor = Color.Transparent,
                            strokeCap = ProgressIndicatorDefaults.CircularIndeterminateStrokeCap
                        )
                    }

                    else -> {
                        MatisseEmptyPlaceholder(
                            modifier = Modifier,
                            includesImage = pageViewState.matisse.mediaType.includesImage,
                            includesVideo = pageViewState.matisse.mediaType.includesVideo
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaGridItem(
    lazyGridItemScope: LazyGridItemScope,
    pageViewState: MatissePageViewState,
    mediaItem: MatisseMediaItem,
    galleryIndex: Int,
    onReturnOnTapMediaClick: (mediaResource: MediaResource) -> Unit
) {
    if (pageViewState.matisse.returnOnTap) {
        MediaItemReturnOnTap(
            modifier = Modifier
                .matisseAnimateItem(lazyGridItemScope = lazyGridItemScope),
            mediaItem = mediaItem,
            imageEngine = pageViewState.matisse.imageEngine,
            onMediaClick = onReturnOnTapMediaClick
        )
    } else {
        MediaItem(
            modifier = Modifier
                .matisseAnimateItem(lazyGridItemScope = lazyGridItemScope),
            mediaItem = mediaItem,
            imageEngine = pageViewState.matisse.imageEngine,
            selectionStateFor = pageViewState.selectionStateFor,
            isSelectionLimitReached = pageViewState.isSelectionLimitReached,
            maxSelectable = pageViewState.matisse.maxSelectable,
            onMediaClick = {
                pageViewState.onMediaClick(galleryIndex)
            },
            onToggleMediaSelection = pageViewState.onToggleMediaSelection
        )
    }
}

@Composable
private fun CaptureItem(
    modifier: Modifier,
    onCaptureClick: () -> Unit
) {
    Box(
        modifier = modifier
            .aspectRatio(ratio = 1f)
            .clip(shape = RoundedCornerShape(size = 4.dp))
            .background(color = colorResource(id = R.color.matisse_capture_background_color))
            .clickable(onClick = onCaptureClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            modifier = Modifier
                .fillMaxSize(fraction = 0.5f),
            painter = painterResource(id = R.drawable.ic_matisse_photo_camera),
            tint = colorResource(id = R.color.matisse_capture_icon_color),
            contentDescription = stringResource(id = R.string.matisse_content_description_capture)
        )
    }
}

@Composable
private fun MediaItem(
    modifier: Modifier,
    mediaItem: MatisseMediaItem,
    imageEngine: ImageEngine,
    selectionStateFor: (mediaId: Long) -> MatisseMediaSelectionState,
    isSelectionLimitReached: () -> Boolean,
    maxSelectable: Int,
    onMediaClick: () -> Unit,
    onToggleMediaSelection: (mediaItem: MatisseMediaItem) -> Unit
) {
    val onCheckedChange = remember(key1 = mediaItem.mediaId, key2 = onToggleMediaSelection) {
        {
            onToggleMediaSelection(mediaItem)
        }
    }
    Box(
        modifier = modifier
            .aspectRatio(ratio = 1f),
        contentAlignment = Alignment.Center
    ) {
        imageEngine.Thumbnail(mediaResource = mediaItem.mediaResource)
        if (mediaItem.mediaResource.isVideo) {
            MatisseVideoOverlay(mediaItem = mediaItem)
        }
        MediaItemSelectionOverlay(
            mediaId = mediaItem.mediaId,
            selectionStateFor = selectionStateFor,
            isSelectionLimitReached = isSelectionLimitReached,
            maxSelectable = maxSelectable,
            onMediaClick = onMediaClick,
            onCheckedChange = onCheckedChange
        )
    }
}

/**
 * 选中状态只在这一层读取：选中表是同一个 SnapshotStateMap，任何写入都会让所有读取方失效，
 * 若在 [MediaItem] 中读取会让每个可见格子的缩略图一起重组。
 */
@Composable
private fun BoxScope.MediaItemSelectionOverlay(
    mediaId: Long,
    selectionStateFor: (mediaId: Long) -> MatisseMediaSelectionState,
    isSelectionLimitReached: () -> Boolean,
    maxSelectable: Int,
    onMediaClick: () -> Unit,
    onCheckedChange: () -> Unit
) {
    val selectionState = selectionStateFor(mediaId)
    MediaItemScrim(
        modifier = Modifier
            .clickable(onClick = onMediaClick),
        isSelected = selectionState.isSelected
    )
    Box(
        modifier = Modifier
            .align(alignment = Alignment.TopEnd)
            .fillMaxSize(fraction = 0.27f),
        contentAlignment = Alignment.Center
    ) {
        MatisseCheckbox(
            modifier = Modifier
                .fillMaxSize(fraction = 0.70f),
            selectionState = selectionState,
            isSelectionLimitReached = isSelectionLimitReached,
            maxSelectable = maxSelectable,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun MediaItemScrim(
    modifier: Modifier,
    isSelected: Boolean
) {
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .background(
                color = colorResource(
                    id = if (isSelected) {
                        R.color.matisse_media_item_scrim_selected_color
                    } else {
                        R.color.matisse_media_item_scrim_unselected_color
                    }
                )
            )
    )
}

@Composable
private fun MediaItemReturnOnTap(
    modifier: Modifier,
    mediaItem: MatisseMediaItem,
    imageEngine: ImageEngine,
    onMediaClick: (mediaResource: MediaResource) -> Unit
) {
    Box(
        modifier = modifier
            .aspectRatio(ratio = 1f)
            .clickable {
                onMediaClick(mediaItem.mediaResource)
            },
        contentAlignment = Alignment.Center
    ) {
        imageEngine.Thumbnail(mediaResource = mediaItem.mediaResource)
        if (mediaItem.mediaResource.isVideo) {
            MatisseVideoOverlay(mediaItem = mediaItem)
        }
    }
}

@Composable
private fun BoxScope.MatisseVideoOverlay(mediaItem: MatisseMediaItem) {
    MatisseVideoIcon(
        modifier = Modifier
            .fillMaxSize(fraction = 0.24f)
    )
    val durationFormatted = mediaItem.durationFormatted
    if (!durationFormatted.isNullOrBlank()) {
        MatisseVideoDurationBadge(
            modifier = Modifier
                .align(alignment = Alignment.BottomEnd)
                .padding(all = 4.dp),
            duration = durationFormatted
        )
    }
}

@Composable
private fun MatisseVideoDurationBadge(
    modifier: Modifier,
    duration: String
) {
    Text(
        modifier = modifier
            .clip(shape = RoundedCornerShape(size = 4.dp))
            .background(color = colorResource(id = R.color.matisse_media_video_duration_background_color))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        text = duration,
        maxLines = 1,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Normal,
        color = colorResource(id = R.color.matisse_media_video_duration_text_color)
    )
}

@Composable
internal fun MatisseVideoIcon(
    modifier: Modifier,
    borderWidth: Dp = 0.5.dp,
    contentDescription: String? = null
) {
    Box(
        modifier = modifier
            .clip(shape = CircleShape)
            .background(color = colorResource(id = R.color.matisse_media_video_icon_background_color))
            .border(
                width = borderWidth,
                color = colorResource(id = R.color.matisse_video_player_controls_border_color),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            modifier = Modifier
                .fillMaxSize(fraction = 0.58f),
            painter = painterResource(id = R.drawable.ic_matisse_play_arrow),
            tint = colorResource(id = R.color.matisse_media_video_icon_color),
            contentDescription = contentDescription
        )
    }
}

@Stable
private fun Modifier.matisseAnimateItem(lazyGridItemScope: LazyGridItemScope): Modifier {
    return with(receiver = lazyGridItemScope) {
        animateItem(
            fadeInSpec = tween(durationMillis = 120),
            fadeOutSpec = tween(durationMillis = 120),
            placementSpec = spring(
                stiffness = Spring.StiffnessMediumLow,
                visibilityThreshold = IntOffset.VisibilityThreshold
            )
        )
    }
}
