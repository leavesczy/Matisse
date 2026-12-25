package github.leavesczy.matisse

import androidx.compose.ui.unit.Constraints
import github.leavesczy.matisse.internal.logic.ImageEngineDecode
import github.leavesczy.matisse.internal.logic.MatisseMediaSelectionState
import github.leavesczy.matisse.internal.logic.MediaStoreThumbnail
import github.leavesczy.matisse.internal.logic.formatMediaDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatisseInternalLogicTest {

    @Test
    fun formatMediaDuration_handlesEdgeAndNormalValues() {
        assertNull(formatMediaDuration(durationMillis = -100L))
        assertNull(formatMediaDuration(durationMillis = 0L))
        assertEquals("00:00", formatMediaDuration(durationMillis = 500L))
        assertEquals("00:15", formatMediaDuration(durationMillis = 15_000L))
        assertEquals("01:05", formatMediaDuration(durationMillis = 65_000L))
        assertEquals("01:01:05", formatMediaDuration(durationMillis = 3_665_000L))
    }

    @Test
    fun matisseMediaSelectionState_formatsOneBasedPosition() {
        val unselected = MatisseMediaSelectionState(isSelected = false, positionIndex = -1)
        assertNull(unselected.positionFormatted)

        val first = MatisseMediaSelectionState(isSelected = true, positionIndex = 0)
        assertEquals("1", first.positionFormatted)

        val third = MatisseMediaSelectionState(isSelected = true, positionIndex = 2)
        assertEquals("3", third.positionFormatted)
    }

    @Test
    fun imageEngineDecode_clampsAndHandlesUnboundedConstraints() {
        val bounded = Constraints(maxWidth = 1080, maxHeight = 2400)
        assertEquals(1080 to 2400, ImageEngineDecode.targetSize(constraints = bounded))
        assertEquals(1080, ImageEngineDecode.previewWidth(constraints = bounded))

        val huge = Constraints(maxWidth = 10000, maxHeight = 10000)
        assertEquals(
            ImageEngineDecode.MAX_BITMAP_DIMENSION to ImageEngineDecode.MAX_BITMAP_DIMENSION,
            ImageEngineDecode.targetSize(constraints = huge)
        )
        assertEquals(
            ImageEngineDecode.MAX_BITMAP_DIMENSION,
            ImageEngineDecode.previewWidth(constraints = huge)
        )

        val unbounded = Constraints()
        assertEquals(
            MediaStoreThumbnail.MAX_DIMENSION to MediaStoreThumbnail.MAX_DIMENSION,
            ImageEngineDecode.targetSize(constraints = unbounded)
        )
        assertEquals(
            ImageEngineDecode.MAX_BITMAP_DIMENSION,
            ImageEngineDecode.previewWidth(constraints = unbounded)
        )
    }

    @Test
    fun mediaStoreThumbnail_isSizeSupportedWithinMaxDimension() {
        assertTrue(MediaStoreThumbnail.isSizeSupported(width = 0, height = 0))
        assertTrue(
            MediaStoreThumbnail.isSizeSupported(
                width = MediaStoreThumbnail.MAX_DIMENSION,
                height = MediaStoreThumbnail.MAX_DIMENSION
            )
        )
        assertFalse(
            MediaStoreThumbnail.isSizeSupported(
                width = MediaStoreThumbnail.MAX_DIMENSION + 1,
                height = MediaStoreThumbnail.MAX_DIMENSION
            )
        )
    }

    @Test
    fun mediaStoreThumbnail_isDecodedThumbnailSharpRejectsExtremeAspectRatios() {
        assertTrue(MediaStoreThumbnail.isDecodedThumbnailSharp(width = 384, height = 512))
        assertTrue(MediaStoreThumbnail.isDecodedThumbnailSharp(width = 100, height = 100))
        assertFalse(MediaStoreThumbnail.isDecodedThumbnailSharp(width = 67, height = 512))
        assertFalse(MediaStoreThumbnail.isDecodedThumbnailSharp(width = 512, height = 67))
        assertFalse(MediaStoreThumbnail.isDecodedThumbnailSharp(width = 0, height = 512))
    }

}
