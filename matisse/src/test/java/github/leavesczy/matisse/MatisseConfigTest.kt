package github.leavesczy.matisse

import androidx.compose.runtime.Composable
import kotlinx.parcelize.Parcelize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatisseConfigTest {

    @Parcelize
    private class FakeImageEngine : ImageEngine {
        @Composable
        override fun Thumbnail(mediaResource: MediaResource) = Unit

        @Composable
        override fun Preview(mediaResource: MediaResource) = Unit
    }

    private val imageEngine = FakeImageEngine()
    private val captureStrategy = MediaStoreCaptureStrategy()

    @Test(expected = IllegalArgumentException::class)
    fun matisse_rejectsNonPositiveMaxSelectable() {
        Matisse(maxSelectable = 0, imageEngine = imageEngine)
    }

    @Test(expected = IllegalArgumentException::class)
    fun matisse_rejectsReturnOnTapWhenMaxSelectableGreaterThanOne() {
        Matisse(maxSelectable = 2, imageEngine = imageEngine, returnOnTap = true)
    }

    @Test(expected = IllegalArgumentException::class)
    fun matisse_rejectsNonPositiveGridColumns() {
        Matisse(maxSelectable = 1, imageEngine = imageEngine, gridColumns = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun matisse_rejectsCaptureStrategyForVideoOnly() {
        Matisse(
            maxSelectable = 1,
            imageEngine = imageEngine,
            mediaType = MediaType.VideoOnly,
            captureStrategy = captureStrategy
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun matisse_rejectsCaptureStrategyWhenMimeTypesMissingJpeg() {
        Matisse(
            maxSelectable = 1,
            imageEngine = imageEngine,
            mediaType = MediaType.MimeTypes(mimeTypes = setOf("image/png")),
            captureStrategy = captureStrategy
        )
    }

    @Test
    fun matisse_acceptsCaptureStrategyWhenMimeTypesIncludesJpeg() {
        Matisse(
            maxSelectable = 1,
            imageEngine = imageEngine,
            returnOnTap = true,
            mediaType = MediaType.MimeTypes(mimeTypes = setOf("image/jpeg", "video/mp4")),
            captureStrategy = captureStrategy
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun mimeTypes_rejectsEmptySet() {
        MediaType.MimeTypes(mimeTypes = emptySet())
    }

    @Test(expected = IllegalArgumentException::class)
    fun mimeTypes_rejectsUnsupportedPrefix() {
        MediaType.MimeTypes(mimeTypes = setOf("application/pdf"))
    }

    @Test
    fun mediaType_includesImageAndVideoFlags() {
        assertTrue(MediaType.ImageOnly.includesImage)
        assertFalse(MediaType.ImageOnly.includesVideo)

        assertFalse(MediaType.VideoOnly.includesImage)
        assertTrue(MediaType.VideoOnly.includesVideo)

        assertTrue(MediaType.ImageAndVideo.includesImage)
        assertTrue(MediaType.ImageAndVideo.includesVideo)

        val imageMime = MediaType.MimeTypes(mimeTypes = setOf("image/png"))
        assertTrue(imageMime.includesImage)
        assertFalse(imageMime.includesVideo)

        val mixedMime = MediaType.MimeTypes(mimeTypes = setOf("image/gif", "video/mp4"))
        assertTrue(mixedMime.includesImage)
        assertTrue(mixedMime.includesVideo)
    }

    @Test
    fun statelessImplementations_supportStructuralEquality() {
        assertEquals(CoilImageEngine(), CoilImageEngine())
        assertEquals(CoilImageEngine().hashCode(), CoilImageEngine().hashCode())

        assertEquals(GlideImageEngine(), GlideImageEngine())
        assertEquals(GlideImageEngine().hashCode(), GlideImageEngine().hashCode())

        assertEquals(MediaStoreCaptureStrategy(), MediaStoreCaptureStrategy())
        assertEquals(MediaStoreCaptureStrategy().hashCode(), MediaStoreCaptureStrategy().hashCode())

        assertEquals(
            Matisse(
                maxSelectable = 3,
                imageEngine = CoilImageEngine(),
                captureStrategy = MediaStoreCaptureStrategy()
            ),
            Matisse(
                maxSelectable = 3,
                imageEngine = CoilImageEngine(),
                captureStrategy = MediaStoreCaptureStrategy()
            )
        )
        assertEquals(
            MatisseCapture(captureStrategy = MediaStoreCaptureStrategy()),
            MatisseCapture(captureStrategy = MediaStoreCaptureStrategy())
        )
    }

}
