package github.leavesczy.matisse.internal.logic

import android.os.Build
import android.provider.MediaStore
import github.leavesczy.matisse.MediaType

internal class MediaSqlSelection(
    val selection: String,
    val selectionArgs: Array<String> = emptyArray()
)

internal object MediaProviderSql {

    private val isAtLeastQ = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /**
     * 取 DATE_ADDED 与 DATE_MODIFIED 中较新者作为排序时间（NULL 视为 0），其次按 `_ID` 降序。
     * 排序值不能为 NULL，否则 keyset 比较条件恒不成立，这些条目不会出现在后续页。
     */
    fun mediaRecencySortExpression(): String {
        val dateAdded = "IFNULL(${MediaStore.MediaColumns.DATE_ADDED}, 0)"
        val dateModified = "IFNULL(${MediaStore.MediaColumns.DATE_MODIFIED}, 0)"
        return "(CASE WHEN $dateAdded > $dateModified THEN $dateAdded ELSE $dateModified END)"
    }

    fun mediaRecencySortOrder(): String {
        val idColumn = MediaStore.MediaColumns._ID
        return "${mediaRecencySortExpression()} DESC, $idColumn DESC"
    }

    fun withMediaStoreStateSelection(selection: String): String {
        val stateSelection = mediaStoreStateSelection()
        return if (stateSelection.isBlank()) {
            selection
        } else {
            "($selection) AND ($stateSelection)"
        }
    }

    /** Android 10+ 排除 pending，Android 11+ 同时排除已进入回收站的条目。 */
    private fun mediaStoreStateSelection(): String {
        return buildString {
            if (isAtLeastQ) {
                val isPendingColumn = MediaStore.MediaColumns.IS_PENDING
                append("($isPendingColumn IS NULL OR $isPendingColumn = 0)")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (isNotEmpty()) {
                    append(" AND ")
                }
                val isTrashedColumn = MediaStore.MediaColumns.IS_TRASHED
                append("($isTrashedColumn IS NULL OR $isTrashedColumn = 0)")
            }
        }
    }

    fun generateSqlSelection(mediaType: MediaType): MediaSqlSelection {
        val mediaTypeColumn = MediaStore.Files.FileColumns.MEDIA_TYPE
        val mediaTypeImage = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
        val mediaTypeVideo = MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
        val mimeTypeColumn = MediaStore.Files.FileColumns.MIME_TYPE
        val queryImageSelection =
            "$mediaTypeColumn = $mediaTypeImage AND $mimeTypeColumn LIKE 'image/%'"
        val queryVideoSelection =
            "$mediaTypeColumn = $mediaTypeVideo AND $mimeTypeColumn LIKE 'video/%'"
        return when (mediaType) {
            MediaType.ImageOnly -> {
                MediaSqlSelection(selection = queryImageSelection)
            }

            MediaType.VideoOnly -> {
                MediaSqlSelection(selection = queryVideoSelection)
            }

            MediaType.ImageAndVideo -> {
                MediaSqlSelection(
                    selection = "$queryImageSelection OR $queryVideoSelection"
                )
            }

            is MediaType.MimeTypes -> {
                val mimeTypes = mediaType.mimeTypes.toList()
                val placeholders = mimeTypes.joinToString(separator = ",") { "?" }
                val mediaTypeConstraint = buildList {
                    if (mediaType.includesImage) {
                        add(element = "$mediaTypeColumn = $mediaTypeImage")
                    }
                    if (mediaType.includesVideo) {
                        add(element = "$mediaTypeColumn = $mediaTypeVideo")
                    }
                }.joinToString(separator = " OR ")
                MediaSqlSelection(
                    selection = "($mediaTypeConstraint) AND $mimeTypeColumn IN ($placeholders)",
                    selectionArgs = mimeTypes.toTypedArray()
                )
            }
        }
    }

}
