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
import kotlinx.coroutines.*
import okhttp3.Call
import okhttp3.Request
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.mediaHttpClient
import uniffi.musicindex_ffi.*

fun downloadNetworkType(dataSaver: Boolean): NetworkType =
    if (dataSaver) NetworkType.UNMETERED else NetworkType.CONNECTED

class WorkDownloadTasks(private val context: Context) : DownloadTasks {
    private val manager get() = WorkManager.getInstance(context)
    private val suspended = ConcurrentHashMap<String, OneTimeWorkRequest>()
    override fun create(job: DownloadJob): String {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val dataSaver = connectivity.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf("feed" to job.feedGuid, "track" to job.trackGuid, "audio" to job.audioUrl))
            .addTag("download").addTag(job.trackGuid)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(downloadNetworkType(dataSaver)).build()).build()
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
    fun transfer(call: Call, files: DownloadFiles, store: (java.io.File) -> Boolean,
        progress: (Double?) -> Unit): DownloadOutcome {
        val temporary = files.temporary()
        var status: UShort? = null
        var retryAfter: String? = null
        return try {
            call.execute().use { response ->
                status = response.code.toUShort()
                retryAfter = response.header("Retry-After")
                if (!response.isSuccessful) return DownloadOutcome.Failed(response.code.toUShort(), response.header("Retry-After"))
                val body = response.body ?: return DownloadOutcome.Failed(response.code.toUShort(), response.header("Retry-After"))
                val length = body.contentLength()
                var received = 0L
                body.byteStream().use { input -> temporary.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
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

class DownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    // The crate sets audioUrl to the current source of the job. The worker downloads that one address.
    private val job get() = DownloadJob(inputData.getString("feed").orEmpty(),
        inputData.getString("track").orEmpty(), inputData.getString("audio").orEmpty(), emptyList(), 0u)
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
        val outcome = completeDownloadTask(center, job, id.toString()) {
          try {
            setForeground(foreground())
            withContext(Dispatchers.IO) {
                coroutineScope {
                    val http = DownloadHttp()
                    val call = http.call(job)
                    val cancel = launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) {
                        try { awaitCancellation() } finally { call.cancel() }
                    }
                    var lastPercent = -1
                    try {
                        http.transfer(call, center.files, { center.store(it, job, id.toString()) }) { fraction ->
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
        return if (outcome is DownloadOutcome.Stored) Result.success() else Result.failure()
    }
}

internal suspend fun completeDownloadTask(center: DownloadCenter, job: DownloadJob, id: String,
    transfer: suspend () -> DownloadOutcome): DownloadOutcome {
    var outcome: DownloadOutcome = DownloadOutcome.Failed(null, null)
    try {
        center.ready.await()
        outcome = transfer()
        return outcome
    } finally {
        center.send(DownloadEvent.Completed(job.trackGuid, id, outcome, center.now()))
    }
}
