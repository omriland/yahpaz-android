package com.yahpz.domain

/** העשרות: comments with photos on an event, any time. Mirrors web `eventEnrichments.ts`. */
const val ENRICHMENTS_LABEL = "העשרות"
const val ENRICHMENT_INPUT_LABEL = "הוספת העשרה"
const val ENRICHMENT_INPUT_PLACEHOLDER = "מה כדאי שהבאים אחריכם ידעו על האירוע?"
const val ENRICHMENT_SUBMIT_LABEL = "הוספה"
const val ENRICHMENT_ADD_IMAGES_LABEL = "הוספת תמונות"
const val ENRICHMENT_REMOVE_IMAGE_LABEL = "הסרת התמונה"
const val ENRICHMENT_IMAGE_LABEL = "תמונה מההעשרה"
const val ENRICHMENTS_EMPTY = "עדיין אין העשרות"
const val ENRICHMENTS_LOADING = "טוען העשרות…"
const val ENRICHMENTS_LOAD_ERROR = "לא הצלחנו לטעון את ההעשרות. נסו שוב."
const val ENRICHMENTS_RETRY_LABEL = "נסו שוב"
const val ENRICHMENT_ADD_ERROR = "ההעשרה לא נשמרה. הטקסט והתמונות נשארו, נסו שוב."
const val ENRICHMENT_EMPTY_ERROR = "כתבו טקסט או צרפו תמונה."
const val ENRICHMENT_IMAGES_CAP_ERROR = "ניתן לצרף עד 5 תמונות להעשרה."
const val ENRICHMENT_GOLD_ERROR = "לא הצלחנו לעדכן את העשרת הזהב. נסו שוב."
const val ENRICHMENT_IMAGE_BAD_TYPE = "לא ניתן לצרף קובץ זה. בחרו תמונה."
const val ENRICHMENT_ADDED = "ההעשרה נוספה"
private const val DELETED_AUTHOR_LABEL = "משתמש שנמחק"

const val ENRICHMENT_IMAGES_MAX = 5

data class EventEnrichment(
    val id: String,
    val authorName: String?,
    val authorCallsign: String?,
    val body: String,
    val imagePaths: List<String>,
    val isGold: Boolean,
    val createdAt: String,
)

fun sortEnrichmentsOldestFirst(items: List<EventEnrichment>): List<EventEnrichment> =
    items.sortedWith(compareBy({ parseServerInstant(it.createdAt) }, { it.id }))

/** Plain text only: trims the outside, unifies line breaks, keeps everything else as typed. */
fun enrichmentBodyForSave(raw: String): String = raw.replace("\r\n", "\n").replace('\r', '\n').trim()

fun canSubmitEnrichment(text: String, imageCount: Int, busy: Boolean): Boolean =
    !busy && imageCount <= ENRICHMENT_IMAGES_MAX && (enrichmentBodyForSave(text).isNotEmpty() || imageCount > 0)

fun enrichmentSaveError(rawMessage: String?): String {
    val raw = rawMessage.orEmpty()
    return when {
        raw.contains("too_many_images") -> ENRICHMENT_IMAGES_CAP_ERROR
        raw.contains("enrichment_empty") -> ENRICHMENT_EMPTY_ERROR
        else -> ENRICHMENT_ADD_ERROR
    }
}

fun enrichmentsHeading(count: Int): String = "$ENRICHMENTS_LABEL ($count)"

fun goldToggleLabel(isGold: Boolean): String = if (isGold) "בטלו העשרת זהב" else "סמנו כהעשרת זהב"

/** Name and callsign as the author is known today; a neutral label when the name is gone. */
fun enrichmentAuthorLabel(item: EventEnrichment): String {
    val name = item.authorName?.trim().orEmpty()
    if (name.isEmpty()) return DELETED_AUTHOR_LABEL
    val callsign = item.authorCallsign?.trim().orEmpty()
    return if (callsign.isEmpty()) name else "$name ($callsign)"
}

fun setEnrichmentGold(items: List<EventEnrichment>, id: String, isGold: Boolean): List<EventEnrichment> =
    items.map { if (it.id == id) it.copy(isGold = isGold) else it }

fun enrichmentImageStoragePath(eventId: String, imageId: String): String = "$eventId/$imageId.jpg"
