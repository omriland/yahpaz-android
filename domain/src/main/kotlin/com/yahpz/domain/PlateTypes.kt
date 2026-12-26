package com.yahpz.domain

private const val THREE_TO_EIGHT_DIGITS_ERROR = "יש להזין 3 עד 8 ספרות."

/**
 * The license plate types a treated vehicle can have. Mirrors web `plateTypes.ts`; the database
 * keeps the same rules and fixes the number to the type on every write.
 */
enum class PlateType(
    val raw: String,
    val label: String,
    /** Fixed letters in front of the digits; empty when the type has none. */
    val letters: String,
    val allowsLetters: Boolean,
    val minLength: Int,
    val maxLength: Int,
    val lengthError: String,
) {
    YELLOW("yellow", "לוחית צהובה", "", false, 5, 8, "יש להזין 5 עד 8 ספרות."),
    MILITARY("military", "רכב צבאי", "צ", false, 3, 8, THREE_TO_EIGHT_DIGITS_ERROR),
    POLICE("police", "רכב משטרה", "מ", false, 3, 8, THREE_TO_EIGHT_DIGITS_ERROR),
    MILITARY_POLICE("military_police", "רכב משטרה צבאית", "מצ", false, 3, 8, THREE_TO_EIGHT_DIGITS_ERROR),
    EMBASSY("embassy", "רכב שגרירות", "", true, 1, 11, "יש להזין עד 11 אותיות ומספרים."),
    ENGINEERING("engineering", "צמ״ה", "", false, 3, 8, THREE_TO_EIGHT_DIGITS_ERROR);

    companion object {
        val DEFAULT = YELLOW

        fun fromRaw(raw: String?): PlateType? = entries.find { it.raw == raw }
    }
}

const val PLATE_TYPE_LABEL = "סוג לוחית"
const val EMBASSY_DIGIT_ERROR = "יש להזין לפחות ספרה אחת."

private val LETTERED_PLATE = Regex("^(צ|מ|מצ)-\\d{3,8}$")
private val EMBASSY_PLATE = Regex("^[0-9A-Zא-ת]{1,11}$")
private val PLATE_LETTER = Regex("[A-Zא-ת]")
private val NOT_PLATE_CHARACTER = Regex("[^0-9A-Za-zא-ת]")

private fun withoutSeparators(type: PlateType, raw: String): String =
    if (type.allowsLetters) raw.replace(NOT_PLATE_CHARACTER, "").uppercase() else digitsOnly(raw)

/** What the number field keeps of the typed or pasted text. */
fun cleanPlateInput(type: PlateType, raw: String): String =
    withoutSeparators(type, raw).take(type.maxLength)

fun plateInputError(type: PlateType, raw: String): String? {
    val value = withoutSeparators(type, raw)
    return when {
        value.length !in type.minLength..type.maxLength -> type.lengthError
        digitsOnly(value).isEmpty() -> EMBASSY_DIGIT_ERROR
        else -> null
    }
}

/** The number as it is saved, with the type's fixed letters and dashes. */
fun storedPlateNumber(type: PlateType, raw: String): String {
    val value = withoutSeparators(type, raw)
    return when {
        type == PlateType.YELLOW -> formatPlate(value)
        type.letters.isEmpty() -> value
        else -> "${type.letters}-$value"
    }
}

private fun plateTypeFromLetters(plateNumber: String): PlateType {
    val letters = LETTERED_PLATE.find(plateNumber)?.groupValues?.get(1)
    if (letters != null) return PlateType.entries.first { it.letters == letters }
    val readsAsEmbassy = EMBASSY_PLATE.matches(plateNumber) &&
        PLATE_LETTER.containsMatchIn(plateNumber) &&
        plateNumber.any { it.isDigit() }
    return if (readsAsEmbassy) PlateType.EMBASSY else PlateType.DEFAULT
}

/** The saved type, or the one the number shows when none was saved with it. */
fun plateTypeFrom(savedType: String?, plateNumber: String): PlateType =
    PlateType.fromRaw(savedType) ?: plateTypeFromLetters(plateNumber.trim())

/** A saved number split for drawing: the fixed letters, then the rest. */
data class PlatePresentation(val letters: String, val serial: String)

fun platePresentation(type: PlateType, plateNumber: String): PlatePresentation = when {
    type == PlateType.YELLOW -> PlatePresentation("", formatPlate(plateNumber))
    type.letters.isEmpty() -> PlatePresentation("", plateNumber)
    else -> PlatePresentation(type.letters, digitsOnly(plateNumber))
}

/** A saved number as plain text, for lists and screen readers. */
fun plateLabel(type: PlateType, plateNumber: String): String {
    val (letters, serial) = platePresentation(type, plateNumber)
    return if (letters.isEmpty()) serial else "$letters-$serial"
}
