package github.leavesczy.matisse

import github.leavesczy.matisse.internal.logic.MediaProviderSql
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaProviderSqlTest {

    @Test
    fun generateSqlSelection_imageOnly() {
        val result = MediaProviderSql.generateSqlSelection(mediaType = MediaType.ImageOnly)
        assertEquals("media_type = 1 AND mime_type LIKE 'image/%'", result.selection)
        assertArrayEquals(emptyArray(), result.selectionArgs)
    }

    @Test
    fun generateSqlSelection_videoOnly() {
        val result = MediaProviderSql.generateSqlSelection(mediaType = MediaType.VideoOnly)
        assertEquals("media_type = 3 AND mime_type LIKE 'video/%'", result.selection)
        assertArrayEquals(emptyArray(), result.selectionArgs)
    }

    @Test
    fun generateSqlSelection_imageAndVideo() {
        val result = MediaProviderSql.generateSqlSelection(mediaType = MediaType.ImageAndVideo)
        assertEquals(
            "media_type = 1 AND mime_type LIKE 'image/%' OR media_type = 3 AND mime_type LIKE 'video/%'",
            result.selection
        )
        assertArrayEquals(emptyArray(), result.selectionArgs)
    }

    @Test
    fun generateSqlSelection_mimeTypesImageOnly_includesImageMediaTypeConstraint() {
        val result = MediaProviderSql.generateSqlSelection(
            mediaType = MediaType.MimeTypes(mimeTypes = setOf("image/png", "image/gif"))
        )
        assertEquals("(media_type = 1) AND mime_type IN (?,?)", result.selection)
        assertEquals(setOf("image/png", "image/gif"), result.selectionArgs.toSet())
    }

    @Test
    fun generateSqlSelection_mimeTypesVideoOnly_includesVideoMediaTypeConstraint() {
        val result = MediaProviderSql.generateSqlSelection(
            mediaType = MediaType.MimeTypes(mimeTypes = setOf("video/mp4"))
        )
        assertEquals("(media_type = 3) AND mime_type IN (?)", result.selection)
        assertArrayEquals(arrayOf("video/mp4"), result.selectionArgs)
    }

    @Test
    fun generateSqlSelection_mimeTypesMixed_includesBothMediaTypeConstraints() {
        val result = MediaProviderSql.generateSqlSelection(
            mediaType = MediaType.MimeTypes(mimeTypes = setOf("image/jpeg", "video/mp4"))
        )
        assertEquals("(media_type = 1 OR media_type = 3) AND mime_type IN (?,?)", result.selection)
        assertEquals(setOf("image/jpeg", "video/mp4"), result.selectionArgs.toSet())
    }

    @Test
    fun mediaRecencySortOrder_usesNullSafeRecencyAndIdDescending() {
        val sortOrder = MediaProviderSql.mediaRecencySortOrder()
        assertTrue(sortOrder.contains("IFNULL(date_added, 0)"))
        assertTrue(sortOrder.contains("IFNULL(date_modified, 0)"))
        assertTrue(sortOrder.endsWith("DESC, _id DESC"))
    }

}
