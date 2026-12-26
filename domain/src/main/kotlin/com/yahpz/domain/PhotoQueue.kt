package com.yahpz.domain

/**
 * Photos saved on the phone and sent when there is signal. A photo keeps the id it will have
 * on the server from the moment it is queued, so sending it twice can never create it twice.
 */

const val PHOTO_QUEUE_HINT = "אין צורך לחכות. התמונות יעלו לבד כשיהיה חיבור."
const val PHOTO_QUEUE_REFUSED = "התמונה לא נשמרה במערכת. נסו שוב או הסירו אותה."
const val PHOTO_QUEUE_RETRY = "ניסיון נוסף"
const val PHOTO_QUEUE_STORE_FAILED = "לא הצלחנו לשמור את התמונה בטלפון. בדקו שיש מקום פנוי ונסו שוב."

/** How long an uploaded photo waits for its vehicle to be saved in the report. */
private const val LINK_WAIT_MS = 14L * 24 * 60 * 60 * 1000

enum class QueuedPhotoState {
    WAITING,
    UPLOADING,
    FAILED,

    /** The photo is on the server; its vehicle is not saved in the report yet. */
    LINKING,
}

data class QueuedPhoto(
    val id: String,
    val userId: String,
    val eventId: String,
    val filePath: String,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
    val takenWhen: EventMediaTakenWhen,
    val caption: String?,
    /** Plate digits rather than row ids: every save of the report replaces the rows. */
    val vehicleDigits: List<String>,
    val owner: MediaPlateOwner?,
    val queuedAt: Long,
    val state: QueuedPhotoState = QueuedPhotoState.WAITING,
    val error: String? = null,
) {
    val isUploaded: Boolean get() = state == QueuedPhotoState.LINKING
}

sealed interface PhotoUploadOutcome {
    data class Saved(val missingDigits: List<String>) : PhotoUploadOutcome
    data object TryLater : PhotoUploadOutcome
    data class Refused(val message: String) : PhotoUploadOutcome
}

/** The next photo to send for this person. An UPLOADING one was cut off when the app was closed. */
fun nextQueuedPhoto(queue: List<QueuedPhoto>, userId: String, tried: Set<String>): QueuedPhoto? =
    queue.firstOrNull { it.userId == userId && it.state != QueuedPhotoState.FAILED && it.id !in tried }

/** The photo's place in the queue after an attempt, or null when nothing is left to do for it. */
fun settleQueuedPhoto(photo: QueuedPhoto, outcome: PhotoUploadOutcome, now: Long): QueuedPhoto? = when (outcome) {
    is PhotoUploadOutcome.Saved -> {
        val worthWaiting = outcome.missingDigits.isNotEmpty() && now - photo.queuedAt < LINK_WAIT_MS
        if (worthWaiting) {
            photo.copy(state = QueuedPhotoState.LINKING, vehicleDigits = outcome.missingDigits, error = null)
        } else {
            null
        }
    }
    PhotoUploadOutcome.TryLater -> if (photo.isUploaded) photo else photo.copy(state = QueuedPhotoState.WAITING, error = null)
    is PhotoUploadOutcome.Refused ->
        if (photo.isUploaded) null else photo.copy(state = QueuedPhotoState.FAILED, error = outcome.message)
}

/** Plate digits of the chosen chips, whether a chip stands for a form vehicle or a saved row. */
fun chosenVehicleDigits(chosen: List<String>, saved: List<EventMediaPlateOption>): List<String> =
    chosen.mapNotNull { key ->
        formVehicleDigits(key) ?: saved.firstOrNull { it.id == key }?.let { plateDigits(it.plateNumber) }
    }.filter { it.isNotEmpty() }.distinct()

fun queuedPhotoLabel(state: QueuedPhotoState): String = when (state) {
    QueuedPhotoState.WAITING -> "ממתינה לחיבור"
    QueuedPhotoState.UPLOADING -> "עולה…"
    QueuedPhotoState.FAILED -> "לא הועלתה"
    QueuedPhotoState.LINKING -> "הועלתה"
}
