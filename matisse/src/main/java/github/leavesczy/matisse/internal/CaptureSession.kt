package github.leavesczy.matisse.internal

import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import androidx.core.os.BundleCompat
import github.leavesczy.matisse.MediaResource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.parcelize.Parcelize

internal sealed class CaptureSession : Parcelable {

    @Parcelize
    data object Idle : CaptureSession()

    @Parcelize
    data object RequestingPermission : CaptureSession()

    @Parcelize
    data class AwaitingCamera(val outputUri: Uri) : CaptureSession()

    @Parcelize
    data class Finalizing(
        val outputUri: Uri,
        val isSuccessful: Boolean
    ) : CaptureSession()

}

internal var Bundle.captureSession: CaptureSession
    get() {
        return BundleCompat.getParcelable(
            this,
            CaptureSession::class.java.name,
            CaptureSession::class.java
        ) ?: CaptureSession.Idle
    }
    set(value) {
        putParcelable(CaptureSession::class.java.name, value)
    }

/**
 * 进程内拍照收尾单飞：Activity 重建导致新旧实例都进入 [CaptureSession.Finalizing] 时，
 * 共用同一次 load/delete；[markDelivered] 仅对第一个调用方返回 true，避免重复回调。
 * 状态以 Uri 与相机结果为 key，每次发起新的拍照会话时清空。
 */
internal object CaptureFinalizeCoordinator {

    private val lock = Any()

    private var runningKey: String? = null

    private var runningDeferred: CompletableDeferred<MediaResource?>? = null

    private var deliveredKey: String? = null

    fun onNewCaptureSession() {
        synchronized(lock = lock) {
            runningKey = null
            runningDeferred = null
            deliveredKey = null
        }
    }

    /** 已有同 key 的收尾在执行时等待其结果，否则执行 [block]；已回调过的 key 直接返回 null。 */
    suspend fun awaitOrRun(
        outputUri: Uri,
        isSuccessful: Boolean,
        block: suspend () -> MediaResource?
    ): MediaResource? {
        return awaitOrRun(
            key = finalizeKey(outputUri = outputUri, isSuccessful = isSuccessful),
            block = block
        )
    }

    internal suspend fun awaitOrRun(
        key: String,
        block: suspend () -> MediaResource?
    ): MediaResource? {
        val deferredToAwait: CompletableDeferred<MediaResource?>
        val shouldRun: Boolean
        synchronized(lock = lock) {
            if (deliveredKey == key) {
                return null
            }
            val existingDeferred = runningDeferred
            if (runningKey == key && existingDeferred != null) {
                deferredToAwait = existingDeferred
                shouldRun = false
            } else {
                val deferred = CompletableDeferred<MediaResource?>()
                runningKey = key
                runningDeferred = deferred
                deferredToAwait = deferred
                shouldRun = true
            }
        }
        if (!shouldRun) {
            return deferredToAwait.await()
        }
        try {
            val result = block()
            deferredToAwait.complete(value = result)
            return result
        } catch (throwable: Throwable) {
            deferredToAwait.completeExceptionally(exception = throwable)
            throw throwable
        } finally {
            synchronized(lock = lock) {
                if (runningKey == key) {
                    runningKey = null
                    runningDeferred = null
                }
            }
        }
    }

    fun markDelivered(outputUri: Uri, isSuccessful: Boolean): Boolean {
        return markDelivered(
            key = finalizeKey(outputUri = outputUri, isSuccessful = isSuccessful)
        )
    }

    internal fun markDelivered(key: String): Boolean {
        synchronized(lock = lock) {
            if (deliveredKey == key) {
                return false
            }
            deliveredKey = key
            return true
        }
    }

    private fun finalizeKey(outputUri: Uri, isSuccessful: Boolean): String {
        return outputUri.toString() + '\u0000' + isSuccessful
    }

}
