package com.yahpz.responder

import android.content.Context
import android.content.SharedPreferences
import com.yahpz.domain.EventDraft
import com.yahpz.domain.EventResponderDraft
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.SecondaryLead
import com.yahpz.domain.TreatedVehicleDraft
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class StashedEventDraft(
    val savedAt: Long,
    val draft: EventDraft,
)

/** What the lead typed into an existing event, and the event as it was before that. */
data class KeptEventEdit(val base: EventDraft, val typed: EventDraft)

/**
 * Local device store for in-progress event drafts.
 * Prevents loss of typed notes, road, location, and assigned responders
 * if the app is closed, rotated, interrupted, or network is unavailable.
 */
object EventDraftStore {
    private const val PREFS = "yahpaz_event_draft"
    private const val KEY_NEW_EVENT = "new_event_draft"
    private const val MAX_AGE_MS = 24 * 60 * 60 * 1000L

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var liveDraft: EventDraft? = null
    private val liveEdits = mutableMapOf<String, KeptEventEdit>()
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
    }

    fun rememberLive(draft: EventDraft) {
        liveDraft = draft
    }

    fun live(): EventDraft? = liveDraft

    fun stash(draft: EventDraft, now: Long = System.currentTimeMillis()) {
        rememberLive(draft)
        val store = prefs ?: return
        val payload = StashedEventPayload(
            savedAt = now,
            draft = draft.toPayload(),
        )
        try {
            store.edit().putString(KEY_NEW_EVENT, json.encodeToString(payload)).apply()
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    fun read(maxAgeMs: Long = MAX_AGE_MS): StashedEventDraft? {
        val store = prefs ?: return liveDraft?.let { StashedEventDraft(System.currentTimeMillis(), it) }
        val raw = try {
            store.getString(KEY_NEW_EVENT, null)
        } catch (_: Exception) {
            null
        } ?: return liveDraft?.let { StashedEventDraft(System.currentTimeMillis(), it) }

        val parsed = try {
            json.decodeFromString<StashedEventPayload>(raw)
        } catch (_: Exception) {
            clear()
            return null
        }

        val age = System.currentTimeMillis() - parsed.savedAt
        if (age > maxAgeMs) {
            clear()
            return null
        }

        val domain = parsed.draft.toDomain()
        liveDraft = domain
        return StashedEventDraft(savedAt = parsed.savedAt, draft = domain)
    }

    /** Details typed into an event that exists, until the server has them. */
    fun keepEdit(userId: String, eventId: String, edit: KeptEventEdit, now: Long = System.currentTimeMillis()) {
        val key = editKey(userId, eventId)
        liveEdits[key] = edit
        val payload = KeptEventEditPayload(now, eventId, edit.base.toPayload(), edit.typed.toPayload())
        runCatching { prefs?.edit()?.putString(key, json.encodeToString(payload))?.apply() }
    }

    fun keptEdit(userId: String, eventId: String): KeptEventEdit? {
        val key = editKey(userId, eventId)
        val store = prefs ?: return liveEdits[key]
        return readEdit(store, key)?.let { KeptEventEdit(it.base.toDomain(), it.typed.toDomain()) }
    }

    fun keptEditIds(userId: String): List<String> {
        val prefix = editKey(userId, "")
        val store = prefs ?: return liveEdits.keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        return store.all.keys.filter { it.startsWith(prefix) }.mapNotNull { readEdit(store, it)?.eventId }
    }

    fun clearEdit(userId: String, eventId: String) {
        val key = editKey(userId, eventId)
        liveEdits.remove(key)
        runCatching { prefs?.edit()?.remove(key)?.apply() }
    }

    private fun editKey(userId: String, eventId: String) = "edit:$userId:$eventId"

    private fun readEdit(store: SharedPreferences, key: String): KeptEventEditPayload? {
        val raw = runCatching { store.getString(key, null) }.getOrNull() ?: return null
        val payload = runCatching { json.decodeFromString<KeptEventEditPayload>(raw) }.getOrNull()
        if (payload != null && System.currentTimeMillis() - payload.savedAt <= MAX_AGE_MS) return payload
        runCatching { store.edit().remove(key).apply() }
        return null
    }

    fun clear() {
        liveDraft = null
        try {
            prefs?.edit()?.remove(KEY_NEW_EVENT)?.apply()
        } catch (_: Exception) {
        }
    }
}

@Serializable
private data class StashedEventPayload(
    val savedAt: Long,
    val draft: StashedEventDraftPayload,
)

@Serializable
private data class KeptEventEditPayload(
    val savedAt: Long,
    val eventId: String,
    val base: StashedEventDraftPayload,
    val typed: StashedEventDraftPayload,
)

@Serializable
private data class StashedEventDraftPayload(
    val eventDate: String = "",
    val policeEventId: String = "",
    val patrolCallsign: String = "",
    val patrolCallsignPrefix: String = "",
    val patrolCallsignNumber: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val eventTypeId: String = "",
    val eventTypeDetail: String = "",
    val roadId: String = "",
    val districtId: String = "",
    val location: String = "",
    val locationPlaceId: String? = null,
    val locationLat: Double? = null,
    val locationLng: Double? = null,
    val locationPinSource: String? = null,
    val locationPinnedAt: String? = null,
    val locationPinnedBy: String? = null,
    val station: String = "",
    val notes: String = "",
    val isCancelled: Boolean = false,
    val busLane: Boolean = false,
    val busLaneLocation: String = "",
    val shiftLeadId: String = "",
    val responders: List<StashedEventResponderPayload> = emptyList(),
    val secondaryLeads: List<StashedSecondaryLeadPayload> = emptyList(),
)

@Serializable
private data class StashedEventResponderPayload(
    val responderId: String,
    val assignmentId: String = "",
    val totalKm: String = "",
    val emergencyMeans: Boolean = false,
    val hasVehicle: Boolean = true,
    val status: String = "pending",
    val treated: List<StashedTreatedVehiclePayload> = emptyList(),
)

@Serializable
private data class StashedTreatedVehiclePayload(
    val vehicleKindId: String,
    val quantity: Int,
)

@Serializable
private data class StashedSecondaryLeadPayload(
    val userId: String,
    val locked: Boolean = false,
    val fullName: String = "",
    val callsign: String = "",
    val addedAt: String? = null,
)

private fun EventDraft.toPayload() = StashedEventDraftPayload(
    eventDate = eventDate,
    policeEventId = policeEventId,
    patrolCallsign = patrolCallsign,
    patrolCallsignPrefix = patrolCallsignPrefix,
    patrolCallsignNumber = patrolCallsignNumber,
    startTime = startTime,
    endTime = endTime,
    eventTypeId = eventTypeId,
    eventTypeDetail = eventTypeDetail,
    roadId = roadId,
    districtId = districtId,
    location = location,
    locationPlaceId = locationPlaceId,
    locationLat = locationLat,
    locationLng = locationLng,
    locationPinSource = locationPinSource,
    locationPinnedAt = locationPinnedAt,
    locationPinnedBy = locationPinnedBy,
    station = station,
    notes = notes,
    isCancelled = isCancelled,
    busLane = busLane,
    busLaneLocation = busLaneLocation,
    shiftLeadId = shiftLeadId,
    responders = responders.map {
        StashedEventResponderPayload(
            responderId = it.responderId,
            assignmentId = it.assignmentId,
            totalKm = it.totalKm,
            emergencyMeans = it.emergencyMeans,
            hasVehicle = it.hasVehicle,
            status = it.status.raw,
            treated = it.treated.map { tv -> StashedTreatedVehiclePayload(tv.vehicleKindId, tv.quantity) },
        )
    },
    secondaryLeads = secondaryLeads.map {
        StashedSecondaryLeadPayload(
            userId = it.userId,
            locked = it.locked,
            fullName = it.fullName,
            callsign = it.callsign,
            addedAt = it.addedAt,
        )
    },
)

private fun StashedEventDraftPayload.toDomain() = EventDraft(
    eventDate = eventDate,
    policeEventId = policeEventId,
    patrolCallsign = patrolCallsign,
    patrolCallsignPrefix = patrolCallsignPrefix,
    patrolCallsignNumber = patrolCallsignNumber,
    startTime = startTime,
    endTime = endTime,
    eventTypeId = eventTypeId,
    eventTypeDetail = eventTypeDetail,
    roadId = roadId,
    districtId = districtId,
    location = location,
    locationPlaceId = locationPlaceId,
    locationLat = locationLat,
    locationLng = locationLng,
    locationPinSource = locationPinSource,
    locationPinnedAt = locationPinnedAt,
    locationPinnedBy = locationPinnedBy,
    station = station,
    notes = notes,
    isCancelled = isCancelled,
    busLane = busLane,
    busLaneLocation = busLaneLocation,
    shiftLeadId = shiftLeadId,
    responders = responders.map {
        EventResponderDraft(
            responderId = it.responderId,
            assignmentId = it.assignmentId,
            totalKm = it.totalKm,
            emergencyMeans = it.emergencyMeans,
            hasVehicle = it.hasVehicle,
            status = ParticipationStatus.fromRaw(it.status),
            treated = it.treated.map { tv -> TreatedVehicleDraft(tv.vehicleKindId, tv.quantity) },
        )
    },
    secondaryLeads = secondaryLeads.map {
        SecondaryLead(
            userId = it.userId,
            locked = it.locked,
            fullName = it.fullName,
            callsign = it.callsign,
            addedAt = it.addedAt,
        )
    },
)
