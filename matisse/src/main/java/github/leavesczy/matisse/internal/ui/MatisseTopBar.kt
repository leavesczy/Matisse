package github.leavesczy.matisse.internal.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import github.leavesczy.matisse.ImageEngine
import github.leavesczy.matisse.R
import github.leavesczy.matisse.internal.logic.DEFAULT_BUCKET_ID
import github.leavesczy.matisse.internal.logic.MatisseBucketListItem

@Composable
internal fun MatisseTopBar(
    modifier: Modifier,
    selectedBucketId: String,
    selectedBucketName: String,
    bucketMenuExpanded: Boolean,
    onToggleBucketMenu: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        StatusBar(modifier = Modifier)
        MatisseTopBarContent(
            modifier = Modifier,
            title = matisseBucketDisplayName(
                bucketId = selectedBucketId,
                bucketName = selectedBucketName
            ),
            bucketMenuExpanded = bucketMenuExpanded,
            onToggleBucketMenu = onToggleBucketMenu
        )
    }
}

@Composable
private fun StatusBar(modifier: Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .background(color = colorResource(id = R.color.matisse_status_bar_background_color))
            .windowInsetsPadding(insets = WindowInsets.statusBarsIgnoringVisibility)
    )
}

@Composable
private fun MatisseTopBarContent(
    modifier: Modifier,
    title: String,
    bucketMenuExpanded: Boolean,
    onToggleBucketMenu: () -> Unit
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (bucketMenuExpanded) 180f else 0f,
        label = "BucketArrowRotation"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height = 52.dp)
            .background(color = colorResource(id = R.color.matisse_top_bar_background_color)),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val onBackPressedDispatcher =
            LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
        Icon(
            modifier = Modifier
                .clickableNoRipple {
                    onBackPressedDispatcher?.onBackPressed()
                }
                .padding(start = 18.dp, end = 14.dp)
                .size(size = 28.dp),
            painter = painterResource(id = R.drawable.ic_matisse_arrow_back),
            tint = colorResource(id = R.color.matisse_top_bar_icon_color),
            contentDescription = null
        )
        Row(
            modifier = Modifier
                .weight(weight = 1f, fill = false)
                .padding(end = 16.dp)
                .clickableNoRipple(onClick = onToggleBucketMenu),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier
                    .weight(weight = 1f, fill = false),
                text = title,
                fontSize = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                fontStyle = FontStyle.Normal,
                fontWeight = FontWeight.Normal,
                color = colorResource(id = R.color.matisse_top_bar_text_color)
            )
            Icon(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(size = 32.dp)
                    .graphicsLayer {
                        rotationZ = arrowRotation
                    },
                painter = painterResource(id = R.drawable.ic_matisse_arrow_drop_down),
                tint = colorResource(id = R.color.matisse_top_bar_icon_color),
                contentDescription = null
            )
        }
    }
}

@Composable
internal fun MatisseBucketPanel(
    modifier: Modifier,
    expanded: Boolean,
    selectedBucketId: String,
    mediaBuckets: List<MatisseBucketListItem>,
    isMediaBucketsLoading: Boolean,
    imageEngine: ImageEngine,
    onBucketClick: (bucketId: String) -> Unit,
    onDismissRequest: () -> Unit
) {
    BackHandler(
        enabled = expanded,
        onBack = onDismissRequest
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
    ) {
        val panelMaxHeight = maxHeight * 0.72f
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color = Color.Black.copy(alpha = 0.45f))
                    .clickableNoRipple(onClick = onDismissRequest)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = panelMaxHeight),
                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                color = colorResource(id = R.color.matisse_dropdown_menu_background_color),
                shadowElevation = 6.dp
            ) {
                if (isMediaBucketsLoading && mediaBuckets.size <= 1) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(size = 28.dp),
                            strokeWidth = 2.dp,
                            color = colorResource(id = R.color.matisse_loading_indicator_color),
                            trackColor = Color.Transparent,
                            strokeCap = ProgressIndicatorDefaults.CircularIndeterminateStrokeCap
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        items(
                            items = mediaBuckets,
                            key = {
                                it.bucketId
                            }
                        ) { bucket ->
                            BucketListItem(
                                bucket = bucket,
                                isSelected = bucket.bucketId == selectedBucketId,
                                imageEngine = imageEngine,
                                onClick = {
                                    onBucketClick(bucket.bucketId)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BucketListItem(
    bucket: MatisseBucketListItem,
    isSelected: Boolean,
    imageEngine: ImageEngine,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(
            space = 12.dp,
            alignment = Alignment.Start
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(size = 52.dp)
                .clip(shape = RoundedCornerShape(size = 4.dp)),
            contentAlignment = Alignment.Center
        ) {
            val coverMedia = bucket.coverMedia
            if (coverMedia == null) {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(color = colorResource(id = R.color.matisse_media_item_background_color))
                )
            } else {
                imageEngine.Thumbnail(mediaResource = coverMedia)
            }
        }
        Text(
            modifier = Modifier
                .weight(weight = 1f),
            text = stringResource(
                id = R.string.matisse_bucket_name_with_count,
                formatArgs = arrayOf<Any>(
                    matisseBucketDisplayName(
                        bucketId = bucket.bucketId,
                        bucketName = bucket.bucketName
                    ),
                    bucket.itemCount
                )
            ),
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            fontStyle = FontStyle.Normal,
            fontWeight = FontWeight.Normal,
            color = colorResource(id = R.color.matisse_dropdown_menu_text_color)
        )
        if (isSelected) {
            Icon(
                modifier = Modifier
                    .size(size = 20.dp),
                painter = painterResource(id = R.drawable.ic_matisse_check),
                tint = colorResource(id = R.color.matisse_loading_indicator_color),
                contentDescription = null
            )
        }
    }
}

@Composable
private fun matisseBucketDisplayName(bucketId: String, bucketName: String): String {
    return if (bucketId == DEFAULT_BUCKET_ID) {
        stringResource(id = R.string.matisse_bucket_all)
    } else {
        bucketName
    }
}
