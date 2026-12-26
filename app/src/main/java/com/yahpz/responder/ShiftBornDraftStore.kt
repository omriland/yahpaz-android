package com.yahpz.responder

import android.content.Context
import android.content.SharedPreferences
import com.yahpz.domain.ShiftBornFillDraft
import com.yahpz.domain.ShiftBornStash
import com.yahpz.domain.ShiftBornTreated
import com.yahpz.domain.isFillDraftStashFresh
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Device copy of a shared shift report that was typed and not saved yet. One per event. */
object ShiftBornDraftStore {
    private const val PREFS = "yahpaz_shift_born_draft"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
    }

    fun stash(eventId: String, stash: ShiftBornStash, now: Long) {
        prefs?.edit()?.putString(eventId, json.encodeToString(stash.toPayload(now)))?.apply()
    }

    fun read(eventId: String, now: Long): ShiftBornStash? {
        val raw = prefs?.getString(eventId, null) ?: return null
        val payload = runCatching { json.decodeFromString<StashedShiftBornPayload>(raw) }.getOrNull()
        if (payload == null || !isFillDraftStashFresh(payload.savedAt, now)) {
            clear(eventId)
            return null
        }
        return payload.toDomain()
    }

    fun clear(eventId: String) {
        prefs?.edit()?.remove(eventId)?.apply()
    }
}

@Serializable
private data class StashedShiftBornPayload(
    val savedAt: Long,
    val baseUpdatedAt: String? = null,
    val baseShiftLeadId: String = "",
    val policeEventId: String = "",
    val treatmentDetail: String = "",
    val treatmentNotes: String = "",
    val roadId: String = "",
    val location: String = "",
    val onSitePatrol: String = "",
    val shiftLeadId: String = "",
    /** Vehicle kind id to its count. */
    val treated: Map<String, Int> = emptyMap(),
    val treatedPlates: List<StashedTreatedPlate> = emptyList(),
)

private fun ShiftBornStash.toPayload(now: Long) = StashedShiftBornPayload(
    savedAt = now,
    baseUpdatedAt = baseUpdatedAt,
    baseShiftLeadId = baseShiftLeadId,
    policeEventId = draft.policeEventId,
    treatmentDetail = draft.treatmentDetail,
    treatmentNotes = draft.treatmentNotes,
    roadId = draft.roadId,
    location = draft.location,
    onSitePatrol = draft.onSitePatrol,
    shiftLeadId = draft.shiftLeadId,
    treated = draft.treated.associate { it.vehicleKindId to it.quantity },
    treatedPlates = draft.treatedPlates.map { it.toStashed() },
)

private fun StashedShiftBornPayload.toDomain() = ShiftBornStash(
    draft = ShiftBornFillDraft(
        policeEventId = policeEventId,
        treatmentDetail = treatmentDetail,
        treatmentNotes = treatmentNotes,
        roadId = roadId,
        location = location,
        treated = treated.map { (kindId, quantity) -> ShiftBornTreated(kindId, quantity) },
        treatedPlates = treatedPlates.map { it.toTreatedPlate() },
        onSitePatrol = onSitePatrol,
        shiftLeadId = shiftLeadId,
    ),
    baseUpdatedAt = baseUpdatedAt,
    baseShiftLeadId = baseShiftLeadId,
)
