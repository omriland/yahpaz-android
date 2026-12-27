package com.yahpz.responder

import com.yahpz.domain.OdometerUnit
import com.yahpz.domain.REPORT_STARTED
import com.yahpz.domain.ReportField
import com.yahpz.domain.ReportProgress
import com.yahpz.domain.ResponderFillDraft
import com.yahpz.domain.ShiftBornFillDraft
import com.yahpz.domain.ShiftBornStash
import com.yahpz.domain.isFillReadOnly
import com.yahpz.domain.plateDigits
import com.yahpz.domain.reportGaps
import com.yahpz.domain.resolveShiftBornStash
import com.yahpz.domain.shiftBornFillAccess
import com.yahpz.domain.shiftReportGaps
import com.yahpz.domain.shouldPreferStashedFillDraft
import com.yahpz.domain.startedReportProgress
import com.yahpz.domain.vehiclePhotosPrompt
import java.time.Instant

/** Which report the drawer completes, and the only fields it asks for. */
data class ReportFillRequest(val eventId: String, val shiftBorn: Boolean, val asked: List<ReportField>)

/** What the drawer may change. The rest of the report stays in [OpenReport]. */
data class ReportValues(
    val car: String = "",
    val odometerStart: String = "",
    val odometerEnd: String = "",
    val roadId: String = "",
    val location: String = "",
    val route: String = "",
    val detail: String = "",
)

sealed interface ReportFinish {
    data object Done : ReportFinish

    /** Something the drawer has no room for, such as a vehicle without a photo. The text is saved. */
    data object NeedsWholeReport : ReportFinish
    data class Refused(val message: String) : ReportFinish
}

/** A started report, loaded for the drawer: the same data and the same saving as the whole report. */
class OpenReport(
    val values: ReportValues,
    val gapsOf: (ReportValues) -> Map<ReportField, String>,
    val finish: suspend (ReportValues) -> ReportFinish,
    /** Keeps what was typed when the drawer closes without finishing. */
    val keep: (ReportValues) -> Unit,
    val cars: List<ResponderVehicle> = emptyList(),
    /** What the readings count, by the chosen car. */
    val unitOf: (ReportValues) -> OdometerUnit = { OdometerUnit.KM },
)

/** What the report drawer does to the app. */
class ReportFillActions(
    /** Null when the report cannot be completed in the drawer. */
    val load: suspend (ReportFillRequest) -> OpenReport?,
    /** The draft of a report the person started, or null when it cannot be read. */
    val loadProgress: suspend (EventListItem) -> ReportProgress?,
    val openWhole: (eventId: String, shiftBorn: Boolean) -> Unit,
    val showToast: (String) -> Unit,
) {
    companion object {
        fun of(app: AppModel) = ReportFillActions(
            load = { if (it.shiftBorn) app.openShiftReport(it.eventId) else app.openOwnReport(it.eventId) },
            loadProgress = { event -> readOwnProgress(event, app.state.value.userId) },
            openWhole = { eventId, shiftBorn -> if (shiftBorn) app.openShiftBornFill(eventId) else app.openFill(eventId) },
            showToast = { app.showToast(it) },
        )
    }
}

/** The text on this phone wins over the server's when it is newer. */
private fun newestDraft(context: FillContext, now: Long): ResponderFillDraft {
    FillDraftStore.live(context.assignmentId)?.let { return it }
    val stash = FillDraftStore.read(context.assignmentId, now) ?: return context.draft
    return stash.draft.takeIf { shouldPreferStashedFillDraft(it, stash.savedAt, context.draft, now) } ?: context.draft
}

private suspend fun readOwnProgress(event: EventListItem, userId: String?): ReportProgress? {
    if (event.responders.none { it.responderId == userId }) return null
    val context = (YahpazAPI.fetchFillContext(event.id) as? FillLoad.Ready)?.context ?: return null
    val draft = newestDraft(context, System.currentTimeMillis())
    // A half-typed plate needs the whole report, where it can be corrected.
    if (draft.treatedPlatePending.isNotBlank()) return REPORT_STARTED
    return startedReportProgress(reportGaps(draft, context.vehicles.map { it.plate }, context.isCancelled).keys)
}

private suspend fun AppModel.openOwnReport(eventId: String): OpenReport? {
    val context = (loadFill(eventId) as? FillLoad.Ready)?.context ?: return null
    if (isFillReadOnly(context.participationStatus, context.eventStatus, context.finalizedAt, context.isCancelled, Instant.now())) return null
    val base = newestDraft(context, System.currentTimeMillis())
    fun request(values: ReportValues, complete: Boolean) = FillSaveRequest(
        fill = context,
        draft = base.with(values),
        complete = complete,
        unfinishedMediaCount = 0,
        photoLinks = emptyList(),
    )
    return OpenReport(
        values = ReportValues(
            car = base.vehiclePlate,
            odometerStart = base.odometerStart,
            odometerEnd = base.odometerEnd,
            route = base.route,
            detail = base.treatmentDetail,
        ),
        gapsOf = { reportGaps(base.with(it), context.vehicles.map { car -> car.plate }, context.isCancelled) },
        finish = { values ->
            val askWhole = base.treatedPlatePending.isNotBlank() || missesVehiclePhotos(eventId, base.treatedPlates)
            val error = saveFill(request(values, complete = !askWhole))
            finished(error, askWhole)
        },
        keep = { values ->
            if (values.changes(base)) {
                FillDraftStore.stash(context.assignmentId, base.with(values), System.currentTimeMillis())
                flushFillDraft(request(values, complete = false))
            }
        },
        cars = context.vehicles,
        unitOf = { context.odometerUnit(it.car) },
    )
}

private suspend fun AppModel.openShiftReport(eventId: String): OpenReport? {
    val loaded = YahpazAPI.fetchShiftBornFillContext(eventId) ?: return null
    val stash = ShiftBornDraftStore.read(eventId, System.currentTimeMillis())
    val resolved = resolveShiftBornStash(loaded.draft, loaded.expectedUpdatedAt, stash)
    val access = shiftBornFillAccess(
        state.value.canManageUnit,
        state.value.userId in loaded.responderIds,
        loaded.status == com.yahpz.domain.EventStatus.DONE,
        loaded.crewWindow,
        Instant.now(),
    )
    // Someone saved over this phone's text: the whole report explains it.
    if (access.readOnly || resolved.serverMovedOn) return null
    val base = resolved.draft
    return OpenReport(
        values = ReportValues(roadId = base.roadId, location = base.location, detail = base.treatmentDetail),
        gapsOf = { shiftReportGaps(base.with(it), loaded.isCancelled) },
        finish = { values ->
            val askWhole = missesVehiclePhotos(eventId, base.treatedPlates)
            val saved = saveShiftBornReport(
                ShiftBornSaveRequest(loaded, base.with(values), complete = !askWhole, reopen = false, photoLinks = emptyList()),
            )
            finished((saved as? ShiftBornSave.Failed)?.message, askWhole)
        },
        keep = { values ->
            if (base.with(values) != base) {
                val kept = ShiftBornStash(base.with(values), loaded.expectedUpdatedAt, loaded.draft.shiftLeadId)
                ShiftBornDraftStore.stash(eventId, kept, System.currentTimeMillis())
            }
        },
    )
}

private fun finished(error: String?, askWhole: Boolean): ReportFinish = when {
    error != null -> ReportFinish.Refused(error)
    askWhole -> ReportFinish.NeedsWholeReport
    else -> ReportFinish.Done
}

private suspend fun missesVehiclePhotos(eventId: String, plates: List<com.yahpz.domain.TreatedPlate>): Boolean =
    plates.isNotEmpty() && vehiclePhotosPrompt(plates, YahpazAPI.fetchEventPhotoCoverage(eventId), emptySet()).isNotEmpty()

private fun ReportValues.changes(base: ResponderFillDraft): Boolean = base.with(this) != base

internal fun ResponderFillDraft.with(values: ReportValues): ResponderFillDraft = copy(
    vehiclePlate = if (plateDigits(values.car) == plateDigits(vehiclePlate)) vehiclePlate else values.car,
    odometerStart = values.odometerStart,
    odometerEnd = values.odometerEnd,
    route = values.route,
    treatmentDetail = values.detail,
)

internal fun ShiftBornFillDraft.with(values: ReportValues): ShiftBornFillDraft =
    copy(roadId = values.roadId, location = values.location, treatmentDetail = values.detail)
