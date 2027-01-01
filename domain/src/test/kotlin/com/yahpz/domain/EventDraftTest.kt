package com.yahpz.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDraftTest {
    private val roads = listOf(
        LookupOption("road-6", "6"),
        LookupOption("road-101", "עירוני (101)"),
    )
    private val districts = listOf(
        LookupOption("d-north", "צפון"),
        LookupOption("d-system", "תחנה / אחר / משוכפל", code = SYSTEM_DISTRICT_CODE),
    )

    private fun draft(
        date: String = "2026-02-02",
        typeId: String = "type-1",
        roadId: String = "road-6",
        districtId: String = "",
        location: String = "",
    ) = EventDraft(
        eventDate = date,
        eventTypeId = typeId,
        roadId = roadId,
        districtId = districtId,
        location = location,
        patrolCallsignNumber = "411",
    )

    @Test
    fun `district lookups follow sort_order not name`() {
        val shuffled = listOf(
            LookupOption("c", "צפון", sortOrder = 2),
            LookupOption("a", "דרום", sortOrder = 1),
            LookupOption("b", "אבן", sortOrder = 3),
        )
        assertEquals(
            listOf("a", "c", "b"),
            sortLookupsBySortOrder(shuffled).map { it.id },
        )
    }

    @Test
    fun `date and type are the minimum`() {
        assertTrue(validateEventDraft(draft()).isEmpty)
        assertEquals(EVENT_DRAFT_DATE_ERROR, validateEventDraft(draft(date = "")).eventDate)
        assertEquals(EVENT_DRAFT_TYPE_ERROR, validateEventDraft(draft(typeId = "")).eventType)
        assertNull(validateEventDraft(draft(roadId = "")).road)
        assertNull(validateEventDraft(draft().copy(patrolCallsignNumber = "")).patrolCallsignNumber)
    }

    @Test
    fun `dd MM yyyy input is accepted as a date`() {
        assertTrue(validateEventDraft(draft(date = "02/02/2026")).isEmpty)
        assertEquals(EVENT_DRAFT_DATE_ERROR, validateEventDraft(draft(date = "32/02/2026")).eventDate)
    }

    @Test
    fun `the system district makes location mandatory`() {
        assertTrue(districtNeedsLocation(districts, "d-system"))
        assertFalse(districtNeedsLocation(districts, "d-north"))
        assertFalse(districtNeedsLocation(districts, ""))
        val errors = validateEventDraft(draft(districtId = "d-system"), districts)
        assertEquals(EVENT_DRAFT_LOCATION_ERROR, errors.location)
        assertEquals(EVENT_DRAFT_FORM_LOCATION_ERROR, errors.formMessage)
        assertTrue(validateEventDraft(draft(districtId = "d-system", location = "כיכר"), districts).isEmpty)
    }

    @Test
    fun `form message falls back to the non-location copy`() {
        assertEquals(EVENT_DRAFT_FORM_ERROR, validateEventDraft(draft(typeId = "")).formMessage)
        assertNull(validateEventDraft(draft(roadId = "")).formMessage)
        assertNull(validateEventDraft(draft()).formMessage)
    }

    @Test
    fun `full save does not require callsign number or road`() {
        assertNull(validateEventDraft(draft().copy(patrolCallsignNumber = "")).patrolCallsignNumber)
        assertNull(validateEventDraft(draft(roadId = "")).road)
        assertTrue(validateEventDraftPartial(draft().copy(patrolCallsignNumber = "")).isEmpty)
    }

    @Test
    fun `crewless events save as drafts`() {
        assertEquals(EventStatus.DRAFT, eventDraftStatus(0))
        assertEquals(EventStatus.IN_PROGRESS, eventDraftStatus(1))
        assertEquals("טרם הוקצו מתנדבים · אירוע בהזנה", eventDraftSummary(0))
        assertEquals("מתנדב אחד משובץ", eventDraftSummary(1))
        assertEquals("3 מתנדבים משובצים", eventDraftSummary(3))
    }

    @Test
    fun `assigned responder caption teaches the tap target then shows filled values`() {
        assertEquals("ק״מ ורכבים שטופלו", EVENT_ASSIGN_EDIT_HINT)
        assertEquals(
            EVENT_ASSIGN_EDIT_HINT,
            assignedResponderCaption(totalKm = "", hasVehicle = true),
        )
        assertEquals(
            "18 ק״מ",
            assignedResponderCaption(totalKm = "18", hasVehicle = true),
        )
        assertEquals(
            EVENT_ASSIGN_EDIT_HINT,
            assignedResponderCaption(totalKm = "12", hasVehicle = false),
        )
    }

    @Test
    fun `the system district defaults to the 101 road`() {
        assertEquals("road-101", defaultRoadIdForSystemDistrict(roads))
        assertNull(defaultRoadIdForSystemDistrict(listOf(LookupOption("a", "6"))))
    }

    @Test
    fun `entering the system district preselects the 101 road`() {
        assertEquals(
            "road-101",
            applyDistrictRoadDefault("", "d-system", districts, roads, currentRoadId = ""),
        )
        assertEquals(
            "road-6",
            applyDistrictRoadDefault("", "d-north", districts, roads, currentRoadId = "road-6"),
        )
        assertEquals(
            "road-6",
            applyDistrictRoadDefault("d-system", "d-system", districts, roads, currentRoadId = "road-6"),
        )
    }

    @Test
    fun `event crew toggles without a ceiling`() {
        var crew = toggleEventResponder(emptyList(), "a")
        crew = toggleEventResponder(crew, "b")
        crew = toggleEventResponder(crew, "c")
        crew = toggleEventResponder(crew, "d")
        assertEquals(listOf("a", "b", "c", "d"), crew.map { it.responderId })
        assertTrue(crew.all { it.emergencyMeans == NEW_RESPONDER_EMERGENCY_MEANS })
        assertEquals(listOf("a", "c", "d"), toggleEventResponder(crew, "b").map { it.responderId })
    }

    @Test
    fun `remove confirm is needed after any lead field is filled`() {
        val empty = EventResponderDraft("r1", assignmentId = "a1")
        assertFalse(eventResponderHasFilledFields(empty))
        assertTrue(eventResponderHasFilledFields(empty.copy(totalKm = "12")))
        assertTrue(eventResponderHasFilledFields(empty.copy(emergencyMeans = true)))
        assertTrue(
            eventResponderHasFilledFields(
                empty.copy(treated = listOf(TreatedVehicleDraft("car", 1))),
            ),
        )
        assertFalse(eventResponderHasFilledFields(empty.copy(totalKm = "12", hasVehicle = false)))
        assertFalse(
            eventResponderHasFilledFields(
                empty.copy(treated = listOf(TreatedVehicleDraft("car", 0))),
            ),
        )
        assertFalse(
            eventResponderHasFilledFields(
                empty.copy(assignmentId = "", emergencyMeans = NEW_RESPONDER_EMERGENCY_MEANS),
            ),
        )
    }

    @Test
    fun `create blocks the lead from assigning themselves`() {
        val crew = listOf(EventResponderDraft("lead"), EventResponderDraft("r2"))
        assertTrue(createIncludesSelfAssign("lead", crew))
        assertFalse(createIncludesSelfAssign("lead", listOf(EventResponderDraft("r2"))))
        assertTrue(isSelfAssignDisabledOnCreate(true, "me", "me"))
        assertFalse(isSelfAssignDisabledOnCreate(false, "me", "me"))
        assertFalse(isSelfAssignDisabledOnCreate(true, "me", "other"))
        assertEquals("לא ניתן לשבץ את יוצר האירוע כמתנדב.", EVENT_SELF_ASSIGN_ON_CREATE_ERROR)
        assertEquals("לא ניתן לשבץ", EVENT_SELF_ASSIGN_DISABLED_HINT)
    }

    @Test
    fun `assignable profiles filter by name and callsign`() {
        val profiles = listOf(
            AssignableProfile("r1", "דנה כהן", "12"),
            AssignableProfile("r2", "יוסי לוי", "44"),
        )
        assertEquals(listOf("r1"), filterAssignableProfiles(profiles, "דנה").map { it.id })
        assertEquals(listOf("r2"), filterAssignableProfiles(profiles, "44").map { it.id })
        assertEquals(2, filterAssignableProfiles(profiles, " ").size)
        assertEquals("דנה כהן · 12", profiles[0].display)
    }

    private fun callsignProfiles(vararg callsigns: String) =
        callsigns.mapIndexed { index, callsign -> AssignableProfile("p$index", "שם $index", callsign) }

    @Test
    fun `a digits search orders volunteers by callsign as numbers`() {
        val profiles = callsignProfiles("815", "874", "528", "598", "823", "418", "873", "228")
        assertEquals(
            listOf("228", "418", "528", "598", "815", "823", "873", "874"),
            filterAssignableProfiles(profiles, "8").map { it.callsign },
        )
        assertEquals(
            listOf("98", "815"),
            filterAssignableProfiles(callsignProfiles("815", "98"), " 8 ").map { it.callsign },
        )
    }

    @Test
    fun `non-numeric callsigns follow in their given order and equal callsigns stay stable`() {
        val mixed = callsignProfiles("ב8", "815", "", "98", "א8")
        assertEquals(
            listOf("98", "815", "ב8", "", "א8"),
            sortByCallsignForNumericQuery(mixed, "8").map { it.callsign },
        )
        assertEquals(
            listOf("p0", "p1", "p2"),
            sortByCallsignForNumericQuery(callsignProfiles("8", "8", "08"), "8").map { it.id },
        )
    }

    @Test
    fun `name and empty searches keep the given order`() {
        val named = listOf(
            AssignableProfile("a", "יוסי א", "815"),
            AssignableProfile("b", "יוסי ב", "98"),
        )
        assertEquals(listOf("a", "b"), filterAssignableProfiles(named, "יוסי").map { it.id })
        assertEquals(listOf("a", "b"), filterAssignableProfiles(named, "  ").map { it.id })
        assertEquals(listOf("a", "b"), sortByCallsignForNumericQuery(named, "a8").map { it.id })
    }

    @Test
    fun `clearing the cancelled flag is allowed for unit managers`() {
        assertNull(canToggleEventCancelled(next = true, canClearCancelled = false))
        assertNull(canToggleEventCancelled(next = false, canClearCancelled = true))
        assertEquals(EVENT_CANCEL_ADMIN_ONLY, canToggleEventCancelled(next = false, canClearCancelled = false))
    }

    @Test
    fun `cancel copy is the web checkbox label`() {
        assertEquals("בוטל", EVENT_CANCELLED_LABEL)
        assertEquals("בוטל", eventCancelToggleLabel(isCancelled = false))
        assertEquals("בוטל", eventCancelToggleLabel(isCancelled = true))
        assertEquals("האירוע סומן כבוטל.", eventCancelToast(isCancelled = true))
        assertEquals("סימון הביטול הוסר.", eventCancelToast(isCancelled = false))
        assertEquals("רק מנהל או אחמ״ש יכולים לבטל סימון בוטל.", EVENT_CANCEL_ADMIN_ONLY)
    }

    @Test
    fun `create form uses the edit cancel control and saves with no responders`() {
        val form = listOf(
            File("../app/src/main/java/com/yahpz/responder/EventFormScreen.kt"),
            File("app/src/main/java/com/yahpz/responder/EventFormScreen.kt"),
        ).first { it.exists() }.readText()
        val checkbox = form.indexOf("label = EVENT_CANCELLED_LABEL")
        assertTrue(checkbox > 0)
        assertFalse(form.substring(checkbox - 80, checkbox).contains("if (editing)"))
        assertTrue(form.contains("respondersForEventCancelToggle("))
        assertTrue(form.contains("isCreate = !editing"))

        val api = listOf(
            File("../app/src/main/java/com/yahpz/responder/YahpazAPI.kt"),
            File("app/src/main/java/com/yahpz/responder/YahpazAPI.kt"),
        ).first { it.exists() }.readText()
        assertTrue(api.contains("isCancelled = draft.isCancelled"))

        val crew = listOf(EventResponderDraft(responderId = "r1"))
        assertTrue(
            respondersForEventCancelToggle(
                isCreate = true,
                nextCancelled = true,
                responders = crew,
            ).isEmpty(),
        )
        assertEquals(
            crew,
            respondersForEventCancelToggle(
                isCreate = false,
                nextCancelled = true,
                responders = crew,
            ),
        )
        assertEquals(
            crew,
            respondersForEventCancelToggle(
                isCreate = true,
                nextCancelled = false,
                responders = crew,
            ),
        )

        val cancelled = draft().copy(
            isCancelled = true,
            responders = emptyList(),
            shiftLeadId = "lead-1",
        )
        val columns = eventPersistColumns(cancelled, districts, "lead-1")
        assertEquals(true, columns["is_cancelled"])
        assertEquals(EventStatus.DRAFT.raw, columns["status"])
        assertEquals(
            EventStatus.DRAFT,
            deriveEventStatusFromDraft(cancelled.responders, isCancelled = true, endTime = cancelled.endTime),
        )
    }

    @Test
    fun `cancelled event with no responders is done only after the lead sets an end time`() {
        assertEquals(EventStatus.DRAFT, deriveEventStatusFromDraft(emptyList(), isCancelled = true))
        assertEquals(
            EventStatus.DONE,
            deriveEventStatusFromDraft(emptyList(), isCancelled = true, endTime = "09:00"),
        )
        assertEquals(
            EventStatus.PARTIAL,
            eventStatusForRowWriteBeforeResponders(
                deriveEventStatusFromDraft(emptyList(), isCancelled = true, endTime = "09:00"),
            ),
        )
        assertEquals(
            EventStatus.DRAFT,
            deriveEventStatusFromDraft(emptyList(), isCancelled = false, endTime = "09:00"),
        )
        assertEquals(
            EventStatus.IN_PROGRESS,
            deriveEventStatusFromDraft(
                listOf(EventResponderDraft(responderId = "r1")),
                isCancelled = true,
                endTime = "09:00",
            ),
        )
    }

    @Test
    fun `event form copy matches the web`() {
        assertEquals("אירוע חדש", EVENT_NEW_TITLE)
        assertEquals("עריכת אירוע", EVENT_EDIT_TITLE)
        assertEquals("שמירה", EVENT_SAVE_TITLE)
        assertEquals("פרטי האירוע", EVENT_FORM_DETAILS_SECTION)
        assertEquals("מתנדבים", EVENT_FORM_RESPONDERS_SECTION)
        assertEquals("זמן התחלה", EVENT_START_TIME_LABEL)
        assertEquals("זמן סיום", EVENT_END_TIME_LABEL)
        assertEquals("עכשיו", TIME_NOW_LABEL)
        assertEquals("האירועים הפעילים שלי", MY_ACTIVE_EVENTS_TITLE)
        assertEquals("מתנדבים", EVENT_ASSIGN_OPEN)
        assertEquals("סגירת הקצאה", EVENT_ASSIGN_CLOSE)
        assertEquals("הסרת מתנדב", EVENT_ASSIGN_REMOVE)
        assertEquals("ק״מ ורכבים שטופלו", EVENT_ASSIGN_EDIT_HINT)
        assertEquals("האם אתה בטוח שברצונך להסיר את דנה?", eventResponderRemoveConfirm("דנה"))
        assertEquals("האם אתה בטוח שברצונך להסיר את מתנדב?", eventResponderRemoveConfirm("  "))
        assertEquals("אוק - מס", EVENT_PATROL_CALLSIGN_LABEL)
        assertEquals("טעינת האירועים נכשלה. בדקו את החיבור ונסו שוב.", UNIT_EVENTS_LOAD_FAILED)
    }

    @Test
    fun `draft save only requires a date`() {
        assertTrue(validateEventDraftPartial(EventDraft(eventDate = "2026-02-02")).isEmpty)
        assertEquals(
            EVENT_DRAFT_DATE_ERROR,
            validateEventDraftPartial(EventDraft(eventDate = "")).eventDate,
        )
    }

    @Test
    fun `fill ready notify fires on assignment even without km`() {
        assertEquals(
            listOf("new"),
            fillReadyNotifyIds(
                previous = emptyList(),
                next = listOf(FillReadyNextRow("new", null)),
            ),
        )
    }

    @Test
    fun `own same-day police id is resumed when create has no id yet`() {
        val mine = SameDayPoliceEventRow(id = "evt-mine", shiftLeadId = "lead-1")
        assertEquals(
            "evt-mine",
            ownResumableEventId(currentEventId = null, viewerLeadId = "lead-1", existing = listOf(mine)),
        )
        assertNull(
            ownResumableEventId(
                currentEventId = null,
                viewerLeadId = "lead-1",
                existing = listOf(mine.copy(shiftLeadId = "other")),
            ),
        )
        assertNull(
            ownResumableEventId(currentEventId = "evt-mine", viewerLeadId = "lead-1", existing = listOf(mine)),
        )
    }

    @Test
    fun `same-day police event id collides unless cancelled, blank, or another date`() {
        val existing = listOf(
            SameDayPoliceEventRow(
                id = "evt-1",
                eventDate = "2026-09-03",
                policeEventId = "12345",
            ),
            SameDayPoliceEventRow(
                id = "evt-cancelled",
                isCancelled = true,
                eventDate = "2026-09-03",
                policeEventId = "99999",
            ),
        )
        assertTrue(
            sameDayPoliceEventIdCollides(
                eventDate = "2026-09-03",
                policeEventId = "12345",
                currentEventId = "evt-new",
                existing = existing,
            ),
        )
        assertFalse(
            sameDayPoliceEventIdCollides(
                eventDate = "2026-09-04",
                policeEventId = "12345",
                currentEventId = "evt-new",
                existing = existing,
            ),
        )
        assertFalse(
            sameDayPoliceEventIdCollides(
                eventDate = "2026-09-03",
                policeEventId = "",
                currentEventId = "evt-new",
                existing = existing,
            ),
        )
        assertFalse(
            sameDayPoliceEventIdCollides(
                eventDate = "2026-09-03",
                policeEventId = "12345",
                currentEventId = "evt-1",
                existing = existing,
            ),
        )
        assertFalse(
            sameDayPoliceEventIdCollides(
                eventDate = "2026-09-03",
                policeEventId = "99999",
                currentEventId = "evt-new",
                existing = existing,
            ),
        )
        assertEquals("כבר קיים אירוע עם המספר הזה באותו תאריך.", POLICE_EVENT_ID_DUPLICATE_ERROR)
    }

    @Test
    fun `fill ready notify still fires when an existing assignment first gets km`() {
        assertEquals(
            listOf("a"),
            fillReadyNotifyIds(
                previous = listOf(FillReadyPreviousRow("a", null)),
                next = listOf(FillReadyNextRow("a", 8.0)),
            ),
        )
    }

    @Test
    fun `done stays off the event row until assigned KM is written`() {
        assertEquals(EventStatus.PARTIAL, eventStatusForRowWriteBeforeResponders(EventStatus.DONE))
        assertEquals(EventStatus.PARTIAL, eventStatusForRowWriteBeforeResponders(EventStatus.PARTIAL))
        assertEquals(EventStatus.IN_PROGRESS, eventStatusForRowWriteBeforeResponders(EventStatus.IN_PROGRESS))
        assertEquals(EventStatus.DRAFT, eventStatusForRowWriteBeforeResponders(EventStatus.DRAFT))
    }

    @Test
    fun `persist failure maps the Hebrew done-guard instead of a network toast`() {
        assertEquals(
            EVENT_DONE_NEEDS_KM_ERROR,
            eventPersistFailure("P0001: $EVENT_DONE_NEEDS_KM_ERROR"),
        )
        assertEquals(EVENT_DONE_NEEDS_END_ERROR, eventPersistFailure(EVENT_DONE_NEEDS_END_ERROR))
        assertEquals(EVENT_DRAFT_SAVE_FAILED, eventPersistFailure("permission denied"))
        assertEquals(EVENT_DRAFT_SAVE_FAILED, eventPersistFailure(null))
        assertEquals(
            "לא ניתן להשלים אירוע לפני הזנת קילומטרים לכל הכוננים.",
            EVENT_DONE_NEEDS_KM_ERROR,
        )
        assertEquals("לא ניתן להשלים אירוע ללא שעת סיום.", EVENT_DONE_NEEDS_END_ERROR)
    }

    @Test
    fun `unit event writes deferred status then promotes after responders`() {
        val api = listOf(
            File("../app/src/main/java/com/yahpz/responder/YahpazAPI.kt"),
            File("app/src/main/java/com/yahpz/responder/YahpazAPI.kt"),
        ).first { it.exists() }.readText()
        assertTrue(api.contains("eventStatusForRowWriteBeforeResponders(nextStatus)"))
        val sync = api.indexOf("syncEventResponders")
        val promote = api.lastIndexOf("promoteEventToDoneIfNeeded")
        assertTrue(sync >= 0 && promote > sync)
        assertTrue(api.contains("EventStatus.DONE.raw"))
    }

    @Test
    fun `kilometer edit does not rewrite the rest of the event`() {
        val previous = draft().copy(
            policeEventId = "3207",
            location = "מחלף גלילות",
            notes = "רכב תקוע בנתיב",
            startTime = "14:05",
            shiftLeadId = "lead-1",
            responders = listOf(
                EventResponderDraft(responderId = "user-1", assignmentId = "a1", totalKm = "", hasVehicle = true),
            ),
        )
        val next = previous.copy(
            responders = listOf(previous.responders[0].copy(totalKm = "42")),
        )
        val patch = changedPersistColumns(
            eventPersistColumns(previous, districts, "lead-1"),
            eventPersistColumns(next, districts, "lead-1"),
        )
        assertTrue(patch.isEmpty())
        assertEquals(
            mapOf("total_km" to 42.0),
            responderLeadPatch(
                previous = previous.responders[0],
                next = next.responders[0],
                startedAt = "2026-10-12T14:05:00",
                endedAt = null,
                previousStartedAt = "2026-10-12T14:05:00",
                previousEndedAt = null,
            ),
        )
        assertFalse(
            shouldRewriteTreatedVehicles(
                listOf(TreatedVehicleDraft("car", 2)),
                listOf(TreatedVehicleDraft("car", 2)),
            ),
        )
        assertFalse(shouldRewriteTreatedVehicles(null, emptyList()))
        val cleared = changedPersistColumns(
            eventPersistColumns(previous, districts, "lead-1"),
            eventPersistColumns(previous.copy(location = "", notes = ""), districts, "lead-1"),
        )
        assertEquals(null, cleared["location"])
        assertEquals(null, cleared["notes"])
        assertFalse(cleared.containsKey("police_event_id"))
    }

    @Test
    fun `typing where the נת״צ is marks it and clearing the text keeps the mark`() {
        assertTrue(busLaneAfterTyping(isMarked = false, location = "נ"))
        assertFalse(busLaneAfterTyping(isMarked = false, location = "  "))
        assertTrue(busLaneAfterTyping(isMarked = true, location = ""))
    }

    @Test
    fun `מיקום הנת״צ is saved trimmed and capped and cleared when erased`() {
        fun saved(location: String) =
            eventPersistColumns(EventDraft(eventDate = "2026-02-02", busLaneLocation = location), emptyList(), "lead-1")
        assertEquals("נתיב ימני", saved("  נתיב ימני ")["bus_lane_location"])
        assertEquals(BUS_LANE_LOCATION_MAX_LENGTH, busLaneLocationForSave("א".repeat(200))?.length)
        assertEquals(mapOf("bus_lane_location" to null), changedPersistColumns(saved("נתיב ימני"), saved("  ")))
        assertTrue(EventDraft(eventDate = "2026-02-02", busLaneLocation = "נתיב").hasDetailBeyondOpen())
    }

    @Test
    fun `פירוט is shown for event type אחר`() {
        val types = listOf(
            LookupOption("crash", "תאונה"),
            LookupOption("other", OTHER_EVENT_TYPE_NAME),
        )
        assertEquals("פירוט", EVENT_TYPE_DETAIL_LABEL)
        assertTrue(isOtherEventTypeName(" אחר "))
        assertFalse(isOtherEventTypeName("תאונה"))
        assertTrue(isOtherEventTypeId("other", types))
        assertFalse(isOtherEventTypeId("crash", types))
        assertFalse(isOtherEventTypeId("", types))
        assertEquals("גרירה", eventTypeDetailForSave(types, "other", "  גרירה  "))
        assertNull(eventTypeDetailForSave(types, "other", "   "))
        assertNull(eventTypeDetailForSave(types, "crash", "גרירה"))
        val long = "א".repeat(EVENT_TYPE_DETAIL_MAX_LENGTH + 10)
        assertEquals(
            EVENT_TYPE_DETAIL_MAX_LENGTH,
            eventTypeDetailForSave(types, "other", long)?.length,
        )
        assertEquals(
            "גרירה",
            eventPersistColumns(
                draft(typeId = "other").copy(eventTypeDetail = "גרירה"),
                districts,
                "lead-1",
                types,
            )["event_type_detail"],
        )
        assertNull(
            eventPersistColumns(
                draft(typeId = "crash").copy(eventTypeDetail = "גרירה"),
                districts,
                "lead-1",
                types,
            )["event_type_detail"],
        )
        assertTrue(EventDraft(eventDate = "2026-02-02", eventTypeDetail = "גרירה").hasDetailBeyondOpen())
    }

    @Test
    fun `תחנה saves only on the system שלוחה`() {
        assertEquals("איילון", stationForSave(districts, "d-system", "  איילון  "))
        assertNull(stationForSave(districts, "d-system", "   "))
        assertNull(stationForSave(districts, "d-north", "איילון"))
        assertEquals("", stationAfterDistrictChange(districts, "d-north", "איילון"))
        assertEquals("איילון", stationAfterDistrictChange(districts, "d-system", "איילון"))
        val long = "א".repeat(STATION_MAX_LENGTH + 10)
        assertEquals(STATION_MAX_LENGTH, stationForSave(districts, "d-system", long)?.length)
    }

    @Test
    fun `persistedEventDraftForRow keeps null event ended_at dirty when UI falls back to responder end time`() {
        val uiDraft = draft().copy(
            eventDate = "16.10.2026",
            policeEventId = "8005",
            startTime = "18:53",
            endTime = "19:37",
            shiftLeadId = "lead-hila",
        )
        val persisted = persistedEventDraftForRow(
            uiDraft = uiDraft,
            storedStartedAt = "2026-10-16T18:53:00",
            storedEndedAt = null,
            responderStartedAts = listOf("2026-10-16T18:53:00"),
            shiftLeadId = "lead-hila",
        )
        assertEquals("", persisted.endTime)
        assertFalse(persisted.forPersistCompare() == uiDraft.forPersistCompare())
        val patch = changedPersistColumns(
            eventPersistColumns(persisted, districts, "lead-hila"),
            eventPersistColumns(uiDraft, districts, "lead-hila"),
        )
        assertEquals("2026-10-16T19:37:00", patch["ended_at"])
    }
}
