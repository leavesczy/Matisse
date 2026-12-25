package github.leavesczy.matisse.internal.ui

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import github.leavesczy.matisse.R
import github.leavesczy.matisse.internal.logic.DEFAULT_BUCKET_ID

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
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 900f
        ),
        label = "BucketArrowRotation"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(color = colorResource(id = R.color.matisse_top_bar_background_color))
            .windowInsetsPadding(
                insets = WindowInsets.safeDrawing.only(sides = WindowInsetsSides.Horizontal)
            )
            .height(height = 52.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val onBackPressedDispatcher =
            LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .clickableNoRipple {
                    onBackPressedDispatcher?.onBackPressed()
                }
                .padding(start = 18.dp, end = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                modifier = Modifier
                    .size(size = 28.dp),
                painter = painterResource(id = R.drawable.ic_matisse_arrow_back),
                tint = colorResource(id = R.color.matisse_top_bar_icon_color),
                contentDescription = stringResource(id = R.string.matisse_content_description_back)
            )
        }
        Row(
            modifier = Modifier
                .weight(weight = 1f, fill = false)
                .fillMaxHeight()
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
                contentDescription = stringResource(id = R.string.matisse_content_description_toggle_buckets)
            )
        }
    }
}

@Composable
internal fun matisseBucketDisplayName(bucketId: String, bucketName: String): String {
    return if (bucketId == DEFAULT_BUCKET_ID) {
        stringResource(id = R.string.matisse_bucket_all)
    } else {
        bucketName
    }
}
