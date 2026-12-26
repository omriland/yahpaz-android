package com.yahpz.domain

const val EVENT_MEDIA_MAX_ORIGINAL_BYTES = 50L * 1024 * 1024
const val EVENT_MEDIA_MAX_OUTPUT_BYTES = (1.5 * 1024 * 1024).toInt()
const val EVENT_MEDIA_MAX_LONG_EDGE = 1600
const val EVENT_MEDIA_TARGET_BYTES = 700 * 1024
val EVENT_MEDIA_QUALITY_STEPS = listOf(0.72, 0.6, 0.5)

/** Photo types the picker accepts by file name when the provider reports no usable type. */
private val IMAGE_MIME_BY_EXTENSION = mapOf(
    "jpg" to "image/jpeg",
    "jpeg" to "image/jpeg",
    "png" to "image/png",
    "webp" to "image/webp",
    "gif" to "image/gif",
    "heic" to "image/heic",
    "heif" to "image/heif",
    "avif" to "image/avif",
)

/**
 * The picked file's type. Some providers report HEIC or AVIF as null or
 * application/octet-stream; the file name's extension then decides.
 */
fun resolvePickedMimeType(reported: String?, fileName: String?): String? {
    val type = reported?.trim()?.lowercase()?.ifEmpty { null }
    if (type != null && type != "application/octet-stream") return type
    val extension = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
    return IMAGE_MIME_BY_EXTENSION[extension] ?: type
}

private val RAW_TYPE = Regex("^image/(x-adobe-dng|dng|x-dng|x-raw|x-[a-z]+-(cr2|cr3|nef|nrw|arw|raf|orf|rw2|pef|srw))$")
private val RAW_EXTENSION = Regex("\\.(dng|arw|cr2|cr3|nef|nrw|raf|orf|rw2|pef|srw|raw)$", RegexOption.IGNORE_CASE)

/** A camera RAW photo. A file whose type is a readable photo is never RAW, whatever its name. */
fun isRawPhotoFile(mimeType: String?, fileName: String?): Boolean {
    val type = mimeType?.trim()?.lowercase().orEmpty()
    if (RAW_TYPE.matches(type)) return true
    if (type in IMAGE_MIME_BY_EXTENSION.values) return false
    return RAW_EXTENSION.containsMatchIn(fileName.orEmpty())
}

fun rejectOriginalFile(mimeType: String, byteSize: Long): String? {
    if (byteSize <= 0L) return EVENT_MEDIA_BAD_TYPE
    if (!mimeType.startsWith("image/")) return EVENT_MEDIA_BAD_TYPE
    if (byteSize > EVENT_MEDIA_MAX_ORIGINAL_BYTES) return EVENT_MEDIA_ORIGINAL_TOO_LARGE
    return null
}

fun targetDimensions(
    width: Int,
    height: Int,
    maxLongEdge: Int = EVENT_MEDIA_MAX_LONG_EDGE,
): Pair<Int, Int> {
    val longEdge = maxOf(width, height)
    if (longEdge <= maxLongEdge) return width to height
    val scale = maxLongEdge.toDouble() / longEdge.toDouble()
    return maxOf(1, kotlin.math.round(width * scale).toInt()) to
        maxOf(1, kotlin.math.round(height * scale).toInt())
}

/** How much to shrink while reading, as a power of two, so a very large photo fits in memory and stays above the target size. */
fun decodeSampleSize(width: Int, height: Int, maxLongEdge: Int = EVENT_MEDIA_MAX_LONG_EDGE): Int {
    var sample = 1
    while (maxOf(width, height) / (sample * 2) >= maxLongEdge) sample *= 2
    return sample
}

fun nextJpegQuality(byteSize: Int, qualityIndex: Int): Double? {
    if (byteSize <= EVENT_MEDIA_TARGET_BYTES) return null
    return EVENT_MEDIA_QUALITY_STEPS.getOrNull(qualityIndex + 1)
}

fun jpegQualityPercent(quality: Double): Int =
    (quality * 100.0).toInt().coerceIn(1, 100)
