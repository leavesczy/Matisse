package github.leavesczy.matisse

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Parcelable
import androidx.compose.runtime.Stable
import androidx.core.app.ActivityCompat
import androidx.core.content.FileProvider
import github.leavesczy.matisse.internal.MatisseLog
import github.leavesczy.matisse.internal.logic.MediaProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 拍照流程的存储策略。
 *
 * Matisse 会先调用 [shouldRequestWriteExternalStoragePermission]；在完成必要的存储写入与相机权限处理后，
 * 再调用 [createCaptureUri] 启动系统相机。相机以成功结果返回后调用 [loadCapturedMedia]；
 * 相机取消、拍照失败，或相机成功返回但 [loadCapturedMedia] 返回 null 或抛出异常时，都会调用
 * [deleteCaptureUri] 清理已创建的资源。启动流程中若已创建 Uri 但未能成功交给系统相机，也会调用
 * [deleteCaptureUri]。若 [createCaptureUri] 返回 null，则不会调用 [deleteCaptureUri]（尚无 Uri 可清理）。
 *
 * 拍照会话会保存在 Activity 状态中：进程被回收后重建时，可能对同一 Uri 再次调用
 * [loadCapturedMedia] 与 [deleteCaptureUri]，实现需要能够重复执行。
 *
 * 实现会随 [Matisse] 或 [MatisseCapture] 通过 Intent 传递，因此实现类及其成员必须满足
 * [Parcelable] 要求。Matisse 从主线程发起拍照策略调用；实现不得阻塞调用线程，文件和
 * ContentResolver 操作应自行切换到合适的后台调度器。
 */
@Stable
interface CaptureStrategy : Parcelable {

    /**
     * 是否需要在拍照前申请 [Manifest.permission.WRITE_EXTERNAL_STORAGE]。
     *
     * 返回 true 时，宿主必须同时在 Manifest 中声明该权限。Android 10 及以上通常应返回 false。
     */
    fun shouldRequestWriteExternalStoragePermission(context: Context): Boolean

    /**
     * 创建供外部相机写入的图片 Uri。
     *
     * Matisse 会通过 `MediaStore.EXTRA_OUTPUT` 传递该 Uri，并授予外部相机临时读写权限。
     * 返回 null 会取消本次拍照，且不会调用 [deleteCaptureUri]；创建失败时应返回 null 而不是抛出异常。
     */
    suspend fun createCaptureUri(context: Context): Uri?

    /**
     * 在外部相机返回后读取拍照结果。
     *
     * 返回 null 表示未能得到有效结果，Matisse 随后会调用 [deleteCaptureUri]，
     * 因此应在返回 null 前给慢写入的相机留出足够的等待时间。
     */
    suspend fun loadCapturedMedia(context: Context, captureUri: Uri): MediaResource?

    /**
     * 清理由 [createCaptureUri] 创建但未产生有效结果的资源。
     *
     * 相机取消、拍照失败，或相机成功但 [loadCapturedMedia] 返回 null 或抛出异常时会调用；
     * 启动流程中已创建但未能成功交给系统相机的 Uri 也会清理。[createCaptureUri] 返回 null 时不会调用本方法。
     * 资源可能已被清理过，实现需要容忍 Uri 已不存在的情况。
     */
    suspend fun deleteCaptureUri(context: Context, captureUri: Uri)

    /**
     * 默认返回格式为 `IMG_yyyyMMdd_HHmmssSSS.jpg` 的名称。
     */
    suspend fun createImageName(context: Context): String {
        val time = SimpleDateFormat("yyyyMMdd_HHmmssSSS", Locale.US).format(Date())
        return "IMG_$time.jpg"
    }

}

/** 相机返回后等待照片写入完成的渐进式轮询参数（前 1 秒每 100ms，后 4 秒每 200ms，共约 5 秒）；超时后 Matisse 会删除该 Uri。 */
private const val CAPTURE_LOAD_FAST_RETRY_TIMES = 10
private const val CAPTURE_LOAD_FAST_RETRY_INTERVAL_MILLIS = 100L
private const val CAPTURE_LOAD_SLOW_RETRY_TIMES = 20
private const val CAPTURE_LOAD_SLOW_RETRY_INTERVAL_MILLIS = 200L

private suspend inline fun pollCapturedMedia(
    load: () -> MediaResource?
): MediaResource? {
    val totalAttempts = CAPTURE_LOAD_FAST_RETRY_TIMES + CAPTURE_LOAD_SLOW_RETRY_TIMES
    repeat(times = totalAttempts) { attempt ->
        load()?.let { return it }
        val delayMillis = if (attempt < CAPTURE_LOAD_FAST_RETRY_TIMES) {
            CAPTURE_LOAD_FAST_RETRY_INTERVAL_MILLIS
        } else {
            CAPTURE_LOAD_SLOW_RETRY_INTERVAL_MILLIS
        }
        delay(timeMillis = delayMillis)
    }
    return null
}

/**
 * 使用 [FileProvider] 创建拍照 Uri 的策略。
 *
 * 宿主必须在 Manifest 中配置 FileProvider，并将其 `authority` 传给 [authority]。当前实现会在
 * `context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)` 中创建文件，FileProvider 路径配置
 * 必须能够映射该目录。照片保存在应用专属外部存储目录，不会写入系统相册，也不需要
 * [Manifest.permission.WRITE_EXTERNAL_STORAGE]。
 * 当前内置实现使用 `.jpg` 文件名，并将返回结果的 MIME 类型固定标记为 `image/jpeg`。
 * 创建文件或生成 Uri 失败（例如 authority 或路径配置不匹配）时 [createCaptureUri] 返回 null。
 * 相机返回后在约 5 秒内轮询文件长度，大于 0 即视为有效；超时仍无内容则返回 null。
 *
 * 如果宿主在 Manifest 中声明了 [Manifest.permission.CAMERA]，Matisse 会在需要时申请该权限；
 * 未声明时则直接调用系统相机。
 *
 * @param authority 与宿主 FileProvider Manifest 配置完全一致的 authority
 */
@Parcelize
data class FileProviderCaptureStrategy(private val authority: String) : CaptureStrategy {

    override fun shouldRequestWriteExternalStoragePermission(context: Context): Boolean {
        return false
    }

    override suspend fun createCaptureUri(context: Context): Uri? {
        return withContext(context = Dispatchers.IO) {
            var file: File? = null
            try {
                val picturesDirectory =
                    picturesDirectory(context = context) ?: return@withContext null
                val imageFile = File(picturesDirectory, createImageName(context = context))
                if (!imageFile.createNewFile()) {
                    return@withContext null
                }
                file = imageFile
                FileProvider.getUriForFile(
                    context,
                    authority,
                    imageFile
                )
            } catch (cancellationException: CancellationException) {
                file?.delete()
                throw cancellationException
            } catch (exception: Exception) {
                MatisseLog.e(throwable = exception)
                // createCaptureUri 返回 null 时不会调用 deleteCaptureUri，已创建的空文件在此删除
                file?.delete()
                null
            }
        }
    }

    override suspend fun loadCapturedMedia(context: Context, captureUri: Uri): MediaResource? {
        return pollCapturedMedia {
            val imageFile = resolveImageFile(context = context, imageUri = captureUri)
            if (imageFile != null && imageFile.length() > 0L) {
                MediaResource(
                    uri = captureUri,
                    mimeType = CAPTURE_OUTPUT_MIME_TYPE
                )
            } else {
                null
            }
        }
    }

    override suspend fun deleteCaptureUri(context: Context, captureUri: Uri) {
        withContext(context = Dispatchers.IO) {
            val imageFile = resolveImageFileBlocking(
                context = context,
                imageUri = captureUri
            )
            if (imageFile != null && imageFile.exists()) {
                imageFile.delete()
            }
        }
    }

    private fun picturesDirectory(context: Context): File? {
        return context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
    }

    private suspend fun resolveImageFile(context: Context, imageUri: Uri): File? {
        return withContext(context = Dispatchers.IO) {
            resolveImageFileBlocking(context = context, imageUri = imageUri)
        }
    }

    private fun resolveImageFileBlocking(context: Context, imageUri: Uri): File? {
        val fileName = imageUri.lastPathSegment
        val directory = picturesDirectory(context = context)
        if (imageUri.authority != authority || fileName.isNullOrBlank() || directory == null) {
            return null
        }
        val file = File(directory, fileName)
        return if (file.isFile && file.exists()) {
            file
        } else {
            null
        }
    }

}

/**
 * 使用 MediaStore 创建拍照 Uri，并将照片写入系统相册的策略。
 *
 * Android 9 及以下，宿主必须在 Manifest 中声明 [Manifest.permission.WRITE_EXTERNAL_STORAGE]，
 * Matisse 会在拍照前申请该权限；Android 10 及以上无需该权限。
 * 当前内置实现使用 `.jpg` 文件名，创建 MediaStore 记录时声明 `image/jpeg`（不设置
 * `IS_PENDING`，以便系统相机可直接写入该 Uri）。相机返回后在约 5 秒内轮询查询该记录：Android 10
 * 及以上仅匹配非 pending，Android 11 及以上同时排除已移入回收站的记录，并校验文件内容非空；
 * 满足条件则沿用 [createCaptureUri] 的 Images Uri，并返回其 MIME 类型（通常仍为 `image/jpeg`），
 * 否则返回 null。
 *
 * 如果宿主在 Manifest 中声明了 [Manifest.permission.CAMERA]，Matisse 会在需要时申请该权限；
 * 未声明时则直接调用系统相机。
 */
@Parcelize
class MediaStoreCaptureStrategy : CaptureStrategy {

    override fun shouldRequestWriteExternalStoragePermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return false
        }
        return ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_DENIED
    }

    override suspend fun createCaptureUri(context: Context): Uri? {
        return MediaProvider.createImageUri(
            context = context,
            imageName = createImageName(context = context),
            mimeType = CAPTURE_OUTPUT_MIME_TYPE
        )
    }

    override suspend fun loadCapturedMedia(context: Context, captureUri: Uri): MediaResource? {
        return pollCapturedMedia {
            val resource = MediaProvider.loadMediaInfo(context = context, uri = captureUri)
            if (resource != null && MediaProvider.hasContent(context = context, uri = captureUri)) {
                MediaResource(
                    uri = captureUri,
                    mimeType = resource.mimeType
                )
            } else {
                null
            }
        }
    }

    override suspend fun deleteCaptureUri(context: Context, captureUri: Uri) {
        MediaProvider.deleteMedia(context = context, uri = captureUri)
    }

    override fun equals(other: Any?): Boolean {
        return this === other || other?.javaClass == javaClass
    }

    override fun hashCode(): Int {
        return javaClass.hashCode()
    }

}

/**
 * 根据系统版本选择存储方式的拍照策略。
 *
 * Android 9 及以下委托给 [fileProviderCaptureStrategy]，照片保存在应用专属外部存储目录；
 * Android 10 及以上委托给 [MediaStoreCaptureStrategy]，照片写入系统相册。
 * 因此，即使宿主仅在新系统上测试，也仍应按照 [FileProviderCaptureStrategy] 的要求完成
 * FileProvider 配置，以兼容 Android 9 及以下设备。
 *
 * @param fileProviderCaptureStrategy Android 9 及以下使用的 FileProvider 策略
 */
@Parcelize
data class SmartCaptureStrategy(private val fileProviderCaptureStrategy: FileProviderCaptureStrategy) :
    CaptureStrategy {

    @IgnoredOnParcel
    private val delegate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStoreCaptureStrategy()
    } else {
        fileProviderCaptureStrategy
    }

    override fun shouldRequestWriteExternalStoragePermission(context: Context): Boolean {
        return delegate.shouldRequestWriteExternalStoragePermission(context = context)
    }

    override suspend fun createCaptureUri(context: Context): Uri? {
        return delegate.createCaptureUri(context = context)
    }

    override suspend fun loadCapturedMedia(context: Context, captureUri: Uri): MediaResource? {
        return delegate.loadCapturedMedia(context = context, captureUri = captureUri)
    }

    override suspend fun deleteCaptureUri(context: Context, captureUri: Uri) {
        delegate.deleteCaptureUri(context = context, captureUri = captureUri)
    }

    override suspend fun createImageName(context: Context): String {
        return delegate.createImageName(context = context)
    }

}
