package github.leavesczy.matisse.internal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import github.leavesczy.matisse.ImageEngine
import github.leavesczy.matisse.R
import github.leavesczy.matisse.internal.logic.MatisseBucketListItem

private const val BUCKET_PANEL_ENTER_MILLIS = 180
private const val BUCKET_PANEL_EXIT_MILLIS = 200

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
            .clipToBounds()
    ) {
        val panelMaxHeight = maxHeight * 0.72f
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(animationSpec = tween(durationMillis = BUCKET_PANEL_ENTER_MILLIS)),
            exit = fadeOut(animationSpec = tween(durationMillis = BUCKET_PANEL_EXIT_MILLIS))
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
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 900f
                ),
                expandFrom = Alignment.Top
            ) + fadeIn(animationSpec = tween(durationMillis = BUCKET_PANEL_ENTER_MILLIS)),
            exit = shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 750f
                ),
                shrinkTowards = Alignment.Top
            ) + fadeOut(animationSpec = tween(durationMillis = BUCKET_PANEL_EXIT_MILLIS))
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = panelMaxHeight),
                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                color = colorResource(id = R.color.matisse_dropdown_menu_background_color)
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
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                insets = WindowInsets.safeDrawing.only(sides = WindowInsetsSides.Horizontal)
                            ),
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
