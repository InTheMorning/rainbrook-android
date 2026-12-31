@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.download

import org.rainbrook.rainbrook.RainbrookApplication
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import okhttp3.Call
import okhttp3.Request
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.audio.AudioCache
import org.rainbrook.rainbrook.audio.AudioCacheRefusedException
import org.rainbrook.rainbrook.audio.AudioFileChangedException
import org.rainbrook.rainbrook.audio.CachedAudio
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import java.io.File
import org.rainbrook.rainbrook.library.mediaHttpClient
import uniffi.musicindex_ffi.*

fun downloadNetworkType(needsUnmetered: Boolean, dataSaver: Boolean): NetworkType =
    if (needsUnmetered || dataSaver) NetworkType.UNMETERED else NetworkType.CONNECTED

class WorkDownloadTasks(private val context: Context) : DownloadTasks {
    private val manager get() = WorkManager.getInstance(context)
    private val suspended = ConcurrentHashMap<String, OneTimeWorkRequest>()
    override fun create(job: DownloadJob, needsUnmetered: Boolean): String {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val dataSaver = connectivity.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        val networkType = downloadNetworkType(needsUnmetered, dataSaver)
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf("feed" to job.feedGuid, "track" to job.trackGuid, "audio" to job.audioUrl,
                "isExplicit" to job.isExplicit, "unmetered" to (networkType == NetworkType.UNMETERED)))
            .addTag("download").addTag(job.trackGuid)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(networkType).build()).build()
        suspended[request.id.toString()] = request
        return request.id.toString()
    }
    override fun resume(id: String) { suspended.remove(id)?.let { manager.enqueue(it) } }
    override fun cancel(id: String) { suspended.remove(id); manager.cancelWorkById(UUID.fromString(id)) }
    override fun recovered(): List<ExistingTask> = manager.getWorkInfosByTag("download").get().map {
        ExistingTask(it.tags.firstOrNull { tag -> tag != "download" && tag != DownloadWorker::class.java.name },
            it.id.toString(), !it.state.isFinished)
    }
}

private class DownloadHttpFailure(val status: UShort, val retryAfter: String?) : IOException()

internal class DownloadCancellation(private val call: Call) {
    private val reader = AtomicReference<CachedAudio.Reader?>()
    @Volatile var canceled = false
        private set

    fun attach(value: CachedAudio.Reader?) {
        reader.set(value)
        if (canceled) value?.cancel()
    }

    fun cancel() {
        canceled = true
        call.cancel()
        reader.get()?.cancel()
    }
}

class DownloadHttp(client: okhttp3.OkHttpClient = mediaHttpClient()) {
    private val client = client.newBuilder().retryOnConnectionFailure(false).addNetworkInterceptor { chain ->
        val response = chain.proceed(chain.request())
        // The binding controls retries (ADR 0010 R-DOWNLOAD-2).
        if (response.code >= 400) {
            val failure = DownloadHttpFailure(response.code.toUShort(), response.header("Retry-After"))
            response.close()
            throw failure
        }
        response
    }.build()
    fun call(job: DownloadJob): Call = client.newCall(Request.Builder().url(job.audioUrl).get().build())
    internal fun transfer(
        job: DownloadJob,
        call: Call,
        files: DownloadFiles,
        cache: AudioCache,
        store: (File) -> Boolean,
        cancellation: DownloadCancellation = DownloadCancellation(call),
        onConnectionError: () -> Unit = {},
        progress: (Double?) -> Unit,
    ): DownloadOutcome {
        val storeIfActive: (File) -> Boolean = { !cancellation.canceled && store(it) }
        return transferCached(job.audioUrl, files, cache, storeIfActive, cancellation, onConnectionError, progress)
            ?: transfer(call, files, storeIfActive, progress, onConnectionError)
    }

    private fun transferCached(
        url: String,
        files: DownloadFiles,
        cache: AudioCache,
        store: (File) -> Boolean,
        cancellation: DownloadCancellation,
        onConnectionError: () -> Unit,
        progress: (Double?) -> Unit,
    ): DownloadOutcome? {
        val reader = cache.openDownload(url) ?: return null
        return try {
            reader.use {
                cancellation.attach(reader)
                val temporary = files.temporary()
                try {
                    val length = reader.length
                    val buffer = ByteArray(64 * 1024)
                    var position = 0L
                    temporary.outputStream().use { output ->
                        while (true) {
                            val count = readDownload(onConnectionError) { reader.read(position, buffer, 0, buffer.size) }
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            position += count
                            progress(length?.takeIf { it > 0 }?.let { position.toDouble() / it })
                        }
                    }
                    if (store(temporary)) DownloadOutcome.Stored else DownloadOutcome.Failed(null, null)
                } finally {
                    temporary.delete()
                }
            }
        } catch (_: AudioFileChangedException) {
            null
        } catch (_: AudioCacheRefusedException) {
            null
        } catch (error: InvalidResponseCodeException) {
            val retryAfter = error.headerFields.entries.firstOrNull { it.key.equals("Retry-After", true) }
            DownloadOutcome.Failed(error.responseCode.toUShort(), retryAfter?.value?.firstOrNull())
        } catch (_: IOException) {
            DownloadOutcome.Failed(null, null)
        } finally {
            cancellation.attach(null)
        }
    }

    fun transfer(call: Call, files: DownloadFiles, store: (java.io.File) -> Boolean,
        progress: (Double?) -> Unit, onConnectionError: () -> Unit = {}): DownloadOutcome {
        val temporary = files.temporary()
        var status: UShort? = null
        var retryAfter: String? = null
        return try {
            readDownload(onConnectionError) { call.execute() }.use { response ->
                status = response.code.toUShort()
                retryAfter = response.header("Retry-After")
                if (!response.isSuccessful) return DownloadOutcome.Failed(response.code.toUShort(), response.header("Retry-After"))
                val body = response.body ?: return DownloadOutcome.Failed(response.code.toUShort(), response.header("Retry-After"))
                val length = body.contentLength()
                var received = 0L
                body.byteStream().use { input -> temporary.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = readDownload(onConnectionError) { input.read(buffer) }
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        received += count
                        progress(if (length > 0) received.toDouble() / length else null)
                    }
                } }
                if (store(temporary)) DownloadOutcome.Stored
                else DownloadOutcome.Failed(response.code.toUShort(), response.header("Retry-After"))
            }
        } catch (error: DownloadHttpFailure) { DownloadOutcome.Failed(error.status, error.retryAfter)
        } catch (_: IOException) { DownloadOutcome.Failed(status, retryAfter)
        } finally { temporary.delete() }
    }
}

private inline fun <T> readDownload(onConnectionError: () -> Unit, read: () -> T): T {
    try {
        return read()
    } catch (error: IOException) {
        if (error !is DownloadHttpFailure && error !is InvalidResponseCodeException &&
            error !is AudioFileChangedException && error !is AudioCacheRefusedException &&
            error !is java.io.FileNotFoundException && error !is java.nio.file.FileSystemException
        ) onConnectionError()
        throw error
    }
}

internal fun waitsForWorkNetwork(
    stoppedForNetwork: Boolean,
    connectionError: Boolean,
    needsUnmetered: Boolean,
    network: DownloadNetwork,
    outcome: DownloadOutcome,
): Boolean = outcome is DownloadOutcome.Failed &&
    (stoppedForNetwork || (connectionError && needsUnmetered && network != DownloadNetwork.NOT_METERED))

class DownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    // The crate sets audioUrl to the current source of the job. The worker downloads that one address.
    private val job get() = DownloadJob(inputData.getBoolean("isExplicit", false), inputData.getString("feed").orEmpty(),
        inputData.getString("track").orEmpty(), inputData.getString("audio").orEmpty(), emptyList(), 0u, group = null)
    private fun foreground(fraction: Double? = null): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("downloads", applicationContext.getString(R.string.download),
            NotificationManager.IMPORTANCE_LOW))
        val notification = NotificationCompat.Builder(applicationContext, "downloads")
            .setSmallIcon(R.drawable.download_default).setContentTitle(applicationContext.getString(R.string.download))
            .setContentText(libraryItemWord(LibraryItemState.Downloading(fraction ?: 0.0),
                (applicationContext as RainbrookApplication).labelLanguage.tag.value))
            .setOngoing(true).setProgress(100, ((fraction ?: 0.0) * 100).toInt(), fraction == null).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(id.hashCode(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else ForegroundInfo(id.hashCode(), notification)
    }
    override suspend fun getForegroundInfo() = foreground()
    override suspend fun doWork(): Result {
        val center = DownloadCenter.get(applicationContext)
        val cache = (applicationContext as RainbrookApplication).audioCache
        val connectivity = applicationContext.getSystemService(ConnectivityManager::class.java)
        val needsUnmetered = inputData.getBoolean("unmetered", false)
        var connectionError = false
        var waiting = false
        val outcome = completeDownloadTask(center, job, id.toString(),
            onStored = { cache.downloadStored(job.audioUrl) },
            deferCompletion = { result ->
                val network = connectivity.currentDownloadNetwork()
                val stoppedForNetwork = if (Build.VERSION.SDK_INT >= 31) {
                    stopReason == WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY
                } else {
                    isStopped && (network == DownloadNetwork.NONE || needsUnmetered && network == DownloadNetwork.METERED)
                }
                waiting = waitsForWorkNetwork(stoppedForNetwork, connectionError, needsUnmetered, network, result)
                waiting
            },
        ) { stored ->
            try {
                setForeground(foreground())
                withContext(Dispatchers.IO) {
                    coroutineScope {
                        val http = DownloadHttp()
                        val call = http.call(job)
                        val cancellation = DownloadCancellation(call)
                        val cancel = launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) {
                            try { awaitCancellation() } finally { cancellation.cancel() }
                        }
                        var lastPercent = -1
                        try {
                            http.transfer(job, call, center.files, cache, store = {
                                center.store(it, job, id.toString()).also { saved -> if (saved) stored() }
                            }, cancellation = cancellation, onConnectionError = { connectionError = true }) { fraction ->
                                val percent = ((fraction ?: 0.0) * 100).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    center.send(DownloadEvent.Progress(job.trackGuid, id.toString(), fraction))
                                    setProgressAsync(workDataOf("fraction" to (fraction ?: 0.0)))
                                    setForegroundAsync(foreground(fraction))
                                }
                            }
                        } finally { cancel.cancel() }
                    }
                }
            } catch (error: CancellationException) { throw error
            } catch (_: Exception) { DownloadOutcome.Failed(null, null) }
        }
        return when {
            outcome is DownloadOutcome.Stored -> Result.success()
            waiting -> Result.retry()
            else -> Result.failure()
        }
    }
}

internal suspend fun completeDownloadTask(
    center: DownloadCenter,
    job: DownloadJob,
    id: String,
    onStored: () -> Unit = {},
    deferCompletion: (DownloadOutcome) -> Boolean = { false },
    transfer: suspend (stored: () -> Unit) -> DownloadOutcome,
): DownloadOutcome {
    val stored = AtomicBoolean()
    var outcome: DownloadOutcome = DownloadOutcome.Failed(null, null)
    try {
        center.ready.await()
        if (center.mayTransfer(job, id)) outcome = transfer { stored.set(true) }
        if (stored.get()) outcome = DownloadOutcome.Stored
        return outcome
    } finally {
        if (stored.get()) outcome = DownloadOutcome.Stored
        if (!deferCompletion(outcome)) center.send(DownloadEvent.Completed(job.trackGuid, id, outcome, center.now()))
        if (outcome == DownloadOutcome.Stored) onStored()
    }
}
