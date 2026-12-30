package com.yahpz.responder

import com.yahpz.domain.EventDraft
import com.yahpz.domain.EventResponderDraft
import com.yahpz.domain.ReportField
import com.yahpz.domain.startedReportProgress
import com.yahpz.domain.AvailabilityStatus
import com.yahpz.domain.AssignableProfile
import com.yahpz.domain.BroadcastCandidate
import com.yahpz.domain.ClosedListItem
import com.yahpz.domain.CurrentShift
import com.yahpz.domain.EventMedia
import com.yahpz.domain.EventMediaPlateOption
import com.yahpz.domain.EventMediaTakenWhen
import com.yahpz.domain.EventStatus
import com.yahpz.domain.FuelQuarterRow
import com.yahpz.domain.LookupOption
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.ProfileVehicle
import com.yahpz.domain.ReportRow
import com.yahpz.domain.ShiftStatus
import com.yahpz.domain.StampTone
import com.yahpz.domain.israelTodayDate
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Made-up people, events and shifts for [ScreenGalleryTest], dated around today. */
object GalleryFixtures {
    const val ME = "me"

    private fun day(offset: Long) = israelTodayDate().plusDays(offset).toString()

    private fun hoursFromNow(hours: Long): Instant = Instant.now().plus(hours, ChronoUnit.HOURS)

    val profile = ProfileRecord(
        id = ME,
        fullName = "נועם כהן",
        email = "noam@example.com",
        callsign = "318",
        phone = "0521112233",
        lifetimeEventCount = 47,
        lifetimeKm = 2314.0,
    )

    private val dana = PersonName("דנה לוי", "12")

    private fun mine(status: ParticipationStatus) = ResponderSummary("p-$status", ME, status, totalKm = 31.0, profile = PersonName("נועם כהן", "318"))

    private fun event(id: String, type: String, road: String, location: String, dayOffset: Long, mine: ParticipationStatus) = EventListItem(
        id = id,
        eventDate = day(dayOffset),
        policeEventId = "44718$dayOffset".replace("-", ""),
        patrolCallsign = "12",
        startedAt = "${day(dayOffset)}T09:12:00+02:00",
        endedAt = "${day(dayOffset)}T10:05:00+02:00",
        createdAt = "${day(dayOffset)}T09:14:00+02:00",
        location = location,
        status = if (mine == ParticipationStatus.DONE) EventStatus.DONE else EventStatus.IN_PROGRESS,
        shiftLeadId = "dana",
        eventType = Named(type),
        road = Named(road),
        shiftLead = dana,
        responders = listOf(
            mine(mine),
            ResponderSummary("p-2", "yael", ParticipationStatus.DONE, totalKm = 12.0, profile = PersonName("יעל מזרחי", "227")),
        ),
    )

    private fun shift(id: String, dayOffset: Long, kind: String, starts: Instant, status: ShiftStatus) = ShiftListItem(
        id = id,
        shiftDate = day(dayOffset),
        shiftKind = kind,
        vehicleType = "patrol_north",
        status = status,
        odometerStart = 120400.0,
        shiftLead = dana,
        startsAt = starts.toString(),
        endsAt = starts.plus(8, ChronoUnit.HOURS).toString(),
        responders = listOf(
            ShiftCrewRow("c1", ME, PersonName("נועם כהן", "318")),
            ShiftCrewRow("c2", "yael", PersonName("יעל מזרחי", "227")),
        ),
        bornEvents = listOf(ShiftBornEvent("b-$id", day(dayOffset), status = EventStatus.IN_PROGRESS, eventType = Named("תאונה"))),
    )

    private val shifts = listOf(
        shift("s-now", 0, "morning", hoursFromNow(-3), ShiftStatus.IN_PROGRESS),
        shift("s-next", 3, "midday", hoursFromNow(72), ShiftStatus.DRAFT),
        shift("s-past", -6, "reinforcement", hoursFromNow(-150), ShiftStatus.IN_PROGRESS),
        shift("s-old", -12, "morning", hoursFromNow(-290), ShiftStatus.CLOSED),
    )

    fun currentShift() = CurrentShift("s-now", "morning", day(0), hoursFromNow(-3), hoursFromNow(5), "patrol_north")

    private val contacts = listOf(
        UnitContact("dana", "דנה לוי", "12", "0521234567", "dana@example.com"),
        UnitContact("yael", "יעל מזרחי", "227", "0542345678", "yael@example.com"),
        UnitContact("avi", "אבי בן־דוד", "104", "0503456789", "avi@example.com"),
        UnitContact("ron", "רון שגיא", "331", null, "ron@example.com"),
        UnitContact("michal", "מיכל אברהם", "52", "0504567890", "michal@example.com"),
    )

    fun volunteer() = AppUiState(
        booting = false,
        userId = ME,
        profile = profile,
        actualRoles = listOf("responder"),
        roles = listOf("responder"),
        events = listOf(
            event("mine-open", "רכב תקוע", "כביש 1", "מחלף לטרון, לכיוון ירושלים", 0, ParticipationStatus.PENDING),
            event("mine-draft", "תאונת דרכים", "כביש 6", "מחלף ניצני עוז", -1, ParticipationStatus.IN_PROGRESS),
            event("mine-done", "פינוי מפגע", "כביש 443", "מחסום מכבים", -2, ParticipationStatus.DONE),
            event("mine-older", "סיוע לנהג", "כביש 2", "מחלף נתניה", -5, ParticipationStatus.DONE),
        ),
        shifts = shifts,
        vehicles = listOf(
            ProfileVehicle("1234567", "TOYOTA COROLLA", "v1", isDefault = true),
            ProfileVehicle("12345678", "HYUNDAI TUCSON", "v2"),
        ),
        contacts = contacts,
    )

    fun lead() = UnitEventsFixtures.leadState().copy(
        profile = profile.copy(id = UnitEventsFixtures.VIEWER, fullName = "עמרי לנדמן", callsign = "12"),
        actualRoles = listOf("admin", "shift_lead", "responder"),
        roles = listOf("admin", "shift_lead", "responder"),
        unitShifts = shifts,
        shifts = shifts,
        contacts = contacts,
        adminUsers = users,
        broadcastCandidates = contacts.map { BroadcastCandidate(it.id, it.email, it.phone, listOf("responder"), hasApp = true) },
        assignableProfiles = contacts.map { AssignableProfile(it.id, it.fullName, it.callsign, hasVehicle = it.id != "ron", volunteerStatus = "active_volunteer") },
        lookups = EventLookups(
            districts = listOf(LookupOption("d1", "מרכז")),
            eventTypes = listOf("תאונה", "תקוע", "נטוש", "הפוך", "גרירה").map { LookupOption(it, it) },
            roads = listOf("כביש 1", "כביש 2", "כביש 6").map { LookupOption(it, it) },
            vehicleKinds = listOf("פרטי", "משאית").map { LookupOption(it, it) },
        ),
    )

    private val users = listOf(
        user("dana", "דנה לוי", "12", listOf("shift_lead", "responder"), AvailabilityStatus.AVAILABLE),
        user("yael", "יעל מזרחי", "227", listOf("responder"), AvailabilityStatus.UNAVAILABLE).copy(availableFrom = day(4)),
        user("avi", "אבי בן־דוד", "104", listOf("responder"), AvailabilityStatus.AVAILABLE).copy(vehicles = emptyList()),
        user("ron", "רון שגיא", "331", listOf("responder"), AvailabilityStatus.AVAILABLE).copy(invitePending = true),
        user("michal", "מיכל אברהם", "52", listOf("responder"), AvailabilityStatus.AVAILABLE).copy(active = false),
    )

    private fun user(id: String, name: String, callsign: String, roles: List<String>, availability: AvailabilityStatus) = AdminUserListItem(
        id = id,
        fullName = name,
        email = "$id@example.com",
        callsign = callsign,
        phone = "0521234567",
        active = true,
        availability = availability,
        availableFrom = null,
        volunteerStatus = "active",
        roles = roles,
        vehicles = listOf(AdminVehicleItem("v-$id", "1234567", "TOYOTA COROLLA", archived = false)),
        addresses = listOf(AdminAddressItem("home", null, "הרצל 10, תל אביב", onMap = true)),
    )

    val reportRows = listOf(
        ReportRow("r1", "יעל מזרחי · 227", "תאונת דרכים · כביש 1, מחלף שורק", "אחמ״ש: דנה לוי", "לפני 3 ימים", "e1", "ממתין לתיעוד", StampTone.PENDING),
        ReportRow("r2", "אבי בן־דוד · 104", "רכב תקוע · כביש 6, מחלף ניצני עוז", "אחמ״ש: דנה לוי", "לפני 5 ימים", "e2", "הדיווח התחיל", StampTone.PENDING),
    )

    val fuel = FuelQuarterWorkbook(
        quarterId = "q",
        year = 2026,
        quarter = 4,
        status = "open",
        monthLabels = listOf("אוקטובר", "נובמבר", "דצמבר"),
        rows = listOf(
            FuelQuarterRow("yael", "יעל מזרחי", "227", true, 40.0, 210.0, 184.5, 96.0, 490.5, 530.5, 53.0, 2, 2, 30.5, "1042, 1043"),
            FuelQuarterRow("avi", "אבי בן־דוד", "104", true, 0.0, 80.0, 0.0, 120.0, 200.0, 200.0, 20.0, 0, 0, 200.0, ""),
        ),
    )

    val listItems = listOf("תאונה", "תקוע", "נטוש", "הפוך", "גרירה").mapIndexed { index, name ->
        ClosedListItem("$index", name, active = name != "הפוך", sortOrder = index)
    }

    private val reports = UnitEventDetailRespondersWrap(
        responders = listOf(
            UnitEventDetailResponderRow(
                id = "p-r1",
                responderId = "r1",
                startedAt = "2026-11-16T07:55:00+02:00",
                endedAt = "2026-11-16T08:40:00+02:00",
                vehiclePlate = "1234567",
                odometerStart = 120400.0,
                odometerEnd = 120431.0,
                totalKm = 31.0,
                route = "כביש 1, מחלף לטרון לשורק",
                treatmentDetail = "פינוי רכב מהשול והכוונת תנועה",
                status = ParticipationStatus.DONE,
                profile = PersonName("יוסי לוי"),
            ),
        ),
    )

    /** A report that misses only its end reading. */
    private fun openReport() = OpenReport(
        values = ReportValues(car = "1234567", odometerStart = "120400", route = "כביש 1", detail = "הכוונת תנועה עד הגעת הגרר"),
        gapsOf = { if (it.odometerEnd.isBlank()) mapOf(ReportField.ODOMETER_END to "יש למלא מד אוץ סיום.") else emptyMap() },
        finish = { ReportFinish.Done },
        keep = {},
    )

    val reportActions = ReportFillActions(
        load = { openReport() },
        loadProgress = { startedReportProgress(listOf(ReportField.ODOMETER_END)) },
        openWhole = { _, _ -> },
        showToast = {},
    )

    private val halfFilled = EventDraft(
        eventDate = "16/11/2026",
        startTime = "09:12",
        shiftLeadId = "dana",
        responders = listOf(EventResponderDraft(responderId = "yael", hasVehicle = true)),
    )

    val leadFill = LeadFillActions(
        load = { LeadEventDraft(halfFilled, halfFilled) },
        save = { _, _, next -> EventSave(next) },
        loadLists = {},
        unavailableIds = { setOf("avi") },
        showToast = { _, _ -> },
    )

    val homeActions = HomeActions(
        refresh = {},
        openEvent = {},
        openShift = {},
        openShifts = {},
        openKm = {},
        saveAvailability = { _, _ -> null },
        report = reportActions,
    )

    private fun photo(id: String, takenWhen: EventMediaTakenWhen, caption: String?, mimeType: String = "image/jpeg") = EventMedia(
        id = id,
        eventId = "e1",
        uploadedBy = "yael",
        uploaderName = "יעל מזרחי",
        treatedPlateIds = listOf("p1"),
        caption = caption,
        takenWhen = takenWhen,
        storagePath = "e1/$id",
        mimeType = mimeType,
        byteSize = 1,
        width = 400,
        height = 400,
        createdAt = hoursFromNow(-1).toString(),
        signedUrl = "https://example.com/$id",
    )

    val photos = EventPhotoSet(
        items = listOf(
            photo("before", EventMediaTakenWhen.BEFORE_TREATMENT, "הרכב לפני הפינוי"),
            photo("after", EventMediaTakenWhen.DURING_AFTER_TREATMENT, null),
            photo("video", EventMediaTakenWhen.DURING_AFTER_TREATMENT, null, "video/mp4"),
        ),
        vehicles = listOf(EventMediaPlateOption("p1", "1234567", "TOYOTA COROLLA", null, null)),
    )

    val eventActions = EventDetailActions(
        close = {},
        edit = {},
        fill = {},
        delete = { null },
        addToMyActive = {},
        removeFromMyActive = {},
        showToast = { _, _ -> },
        loadResponders = { reports },
        loadPhotos = { photos },
        enrichments = EnrichmentActions(
            load = { emptyList() },
            add = { _, _, _ -> null },
            setGold = { _, _ -> },
            imageUrl = { null },
        ),
        lead = UnitEventsFixtures.noOpActions.fill,
        report = reportActions,
    )
}
