package com.yahpz.responder

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yahpz.domain.EventMediaTakenWhen
import com.yahpz.domain.MediaPlateOwner
import com.yahpz.domain.PhotoUploadOutcome
import com.yahpz.domain.QueuedPhoto
import com.yahpz.domain.QueuedPhotoState
import com.yahpz.domain.nextQueuedPhoto
import com.yahpz.domain.settleQueuedPhoto
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Photos wait here, on the phone, until they are on the server. The queue outlives the screen,
 * the app and a restart of the phone; Android wakes the upload when there is a connection.
 */
@SuppressLint("StaticFieldLeak") // Only ever holds the application context.
object PhotoQueue {
    private const val PREFS = "yahpaz_photo_queue"
    private const val KEY = "queue"
    private const val WORK_NAME = "photo-upload"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sending = Mutex()
    private val queue = MutableStateFlow<List<QueuedPhoto>>(emptyList())
    private var context: Context? = null
    private var prefs: SharedPreferences? = null

    /** Sends one photo. Replaced in tests. */
    internal var sendPhoto: suspend (QueuedPhoto) -> PhotoUploadOutcome = YahpazAPI::sendQueuedPhoto

    val photos: StateFlow<List<QueuedPhoto>> = queue.asStateFlow()

    fun init(appContext: Context) {
        if (context != null) return
        context = appContext.applicationContext
        prefs = appContext.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        queue.value = readSaved()
    }

    /** Where a photo's file lives until it is uploaded. */
    fun newFile(context: Context, photoId: String): File =
        File(File(context.filesDir, "photo_queue").apply { mkdirs() }, photoId)

    /** False when the phone could not keep the queue, for example because its storage is full. */
    fun add(photo: QueuedPhoto): Boolean {
        val kept = change { it + photo }
        if (kept) sendSoon() else change { photos -> photos.filterNot { it.id == photo.id } }
        return kept
    }

    fun retry(photoId: String) {
        change { photos -> photos.map { if (it.id == photoId) it.copy(state = QueuedPhotoState.WAITING, error = null) else it } }
        sendSoon()
    }

    fun remove(photoId: String) {
        val photo = queue.value.firstOrNull { it.id == photoId } ?: return
        change { photos -> photos.filterNot { it.id == photoId } }
        File(photo.filePath).delete()
    }

    fun holds(photoId: String): Boolean = queue.value.any { it.id == photoId }

    /** Tries right away, and leaves Android a job for when there is a connection. */
    fun sendSoon() {
        if (queue.value.none { it.state != QueuedPhotoState.FAILED }) return
        scope.launch {
            if (!sendAll()) scheduleForConnection()
        }
    }

    /** True when nothing is left that a later try could send. */
    suspend fun sendAll(): Boolean = sending.withLock {
        val userId = YahpazAPI.sessionUserId() ?: return true
        if (YahpazAPI.isSignInWaitingForConnection()) return queue.value.none { it.userId == userId }
        val tried = mutableSetOf<String>()
        var allSettled = true
        var photo = nextQueuedPhoto(queue.value, userId, tried)
        while (photo != null) {
            tried += photo.id
            if (!photo.isUploaded) replace(photo.copy(state = QueuedPhotoState.UPLOADING))
            val outcome = sendPhoto(photo)
            val settled = settleQueuedPhoto(photo, outcome, System.currentTimeMillis())
            if (settled == null) remove(photo.id) else replace(settled)
            if (settled?.isUploaded == true) File(photo.filePath).delete()
            // The next one still gets its turn: a heavy video must not hold up the photos behind it.
            if (outcome == PhotoUploadOutcome.TryLater) allSettled = false
            photo = nextQueuedPhoto(queue.value, userId, tried)
        }
        allSettled
    }

    private fun scheduleForConnection() {
        val appContext = context ?: return
        val request = OneTimeWorkRequestBuilder<PhotoUploadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    private fun replace(photo: QueuedPhoto) {
        change { photos -> photos.map { if (it.id == photo.id) photo else it } }
    }

    @Synchronized
    private fun change(edit: (List<QueuedPhoto>) -> List<QueuedPhoto>): Boolean {
        val next = edit(queue.value)
        queue.value = next
        return prefs?.edit()?.putString(KEY, json.encodeToString(next.map { it.toSaved() }))?.commit() ?: false
    }

    private fun readSaved(): List<QueuedPhoto> {
        val raw = prefs?.getString(KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<SavedPhoto>>(raw) }.getOrDefault(emptyList())
            .mapNotNull { it.toQueued() }
    }
}

/** Runs when Android sees a connection, also when the app is closed. */
class PhotoUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (PhotoQueue.sendAll()) Result.success() else Result.retry()
}

@Serializable
private data class SavedPhoto(
    val id: String,
    val userId: String,
    val eventId: String,
    val filePath: String,
    val mimeType: String,
    val width: Int? = null,
    val height: Int? = null,
    val takenWhen: String,
    val caption: String? = null,
    val vehicleDigits: List<String> = emptyList(),
    val responderOwnerId: String? = null,
    val eventOwnerId: String? = null,
    val queuedAt: Long,
    val state: String,
    val error: String? = null,
) {
    fun toQueued(): QueuedPhoto? {
        val savedState = QueuedPhotoState.entries.firstOrNull { it.name == state } ?: return null
        return QueuedPhoto(
            id = id,
            userId = userId,
            eventId = eventId,
            filePath = filePath,
            mimeType = mimeType,
            width = width,
            height = height,
            takenWhen = EventMediaTakenWhen.entries.firstOrNull { it.raw == takenWhen } ?: return null,
            caption = caption,
            vehicleDigits = vehicleDigits,
            owner = responderOwnerId?.let { MediaPlateOwner.Responder(it) } ?: eventOwnerId?.let { MediaPlateOwner.Event(it) },
            queuedAt = queuedAt,
            // Nothing is uploading in an app that has just started.
            state = if (savedState == QueuedPhotoState.UPLOADING) QueuedPhotoState.WAITING else savedState,
            error = error,
        )
    }
}

private fun QueuedPhoto.toSaved() = SavedPhoto(
    id = id,
    userId = userId,
    eventId = eventId,
    filePath = filePath,
    mimeType = mimeType,
    width = width,
    height = height,
    takenWhen = takenWhen.raw,
    caption = caption,
    vehicleDigits = vehicleDigits,
    responderOwnerId = (owner as? MediaPlateOwner.Responder)?.eventResponderId,
    eventOwnerId = (owner as? MediaPlateOwner.Event)?.eventId,
    queuedAt = queuedAt,
    state = state.name,
    error = error,
)
