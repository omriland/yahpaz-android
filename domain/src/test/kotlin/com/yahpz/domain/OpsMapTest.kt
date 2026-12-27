package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpsMapTest {
    private fun pin(
        userId: String = "u1",
        callsign: String = "336",
        kind: AddressKind = AddressKind.HOME,
        lat: Double = 32.0,
        lng: Double = 34.8,
        status: VolunteerStatus = VolunteerStatus.ACTIVE_VOLUNTEER,
        availability: AvailabilityStatus = AvailabilityStatus.AVAILABLE,
        availableFrom: String? = null,
    ) = MapPin(
        userId = userId,
        fullName = "Test",
        callsign = callsign,
        kind = kind,
        name = addressKindLabel(kind),
        label = mapPinLabel(callsign, kind),
        formattedAddress = "Somewhere",
        lat = lat,
        lng = lng,
        volunteerStatus = status,
        availability = availability,
        availableFrom = availableFrom,
    )

    @Test
    fun mapPinsFromUnitRowsHidesAdminStatuses() {
        val rows = listOf(
            UnitMapPinRow(
                userId = "a",
                fullName = "A",
                callsign = "1",
                kind = AddressKind.HOME,
                label = null,
                formattedAddress = "x",
                lat = 32.0,
                lng = 34.8,
                volunteerStatus = VolunteerStatus.ADMINISTRATION,
                availability = AvailabilityStatus.AVAILABLE,
                availableFrom = null,
            ),
            UnitMapPinRow(
                userId = "b",
                fullName = "B",
                callsign = "2",
                kind = AddressKind.WORK,
                label = null,
                formattedAddress = "y",
                lat = 32.1,
                lng = 34.9,
                volunteerStatus = VolunteerStatus.PHONE_TRAINING,
                availability = AvailabilityStatus.AVAILABLE,
                availableFrom = null,
            ),
        )
        val pins = mapPinsFromUnitRows(rows)
        assertEquals(1, pins.size)
        assertEquals("b", pins[0].userId)
        assertEquals(MapUserPinTone.PHONE_TRAINING, mapUserPinChrome(pins[0]).tone)
    }

    @Test
    fun nearbyPicksClosestAddressPerUserWithin30km() {
        val pins = listOf(
            pin(userId = "u1", callsign = "A", lat = 32.0, lng = 34.8),
            pin(userId = "u1", callsign = "A", kind = AddressKind.WORK, lat = 32.05, lng = 34.85),
            pin(userId = "u2", callsign = "B", lat = 33.5, lng = 35.5),
        )
        val nearby = nearbyResponders(pins, 32.0, 34.8, maxKm = 30.0)
        assertEquals(1, nearby.size)
        assertEquals("u1", nearby[0].userId)
        assertEquals(AddressKind.HOME, nearby[0].kind)
    }

    private val beitShemesh = MapPoint(31.747, 34.988)
    private val modiin = MapPoint(31.899, 35.010)
    private val roadKm = mapOf(beitShemesh to 20.8, modiin to 14.0)

    private fun pinAt(point: MapPoint, userId: String, kind: AddressKind = AddressKind.HOME) =
        pin(userId = userId, callsign = userId, kind = kind, lat = point.lat, lng = point.lng)

    /** Around the Shaar HaGai interchange: Beit Shemesh is closer on the map, Modiin is closer by road. */
    @Test
    fun nearbySortsByTheDriveAndNotByTheStraightLine() {
        val pins = listOf(pinAt(beitShemesh, "a"), pinAt(modiin, "b"))
        assertEquals(listOf("a", "b"), nearbyResponders(pins, 31.815, 35.024).map { it.userId })
        val byRoad = nearbyResponders(pins, 31.815, 35.024, roadKm = roadKm)
        assertEquals(listOf("b" to 14.0, "a" to 20.8), byRoad.map { it.userId to it.km })
        assertEquals("14 ק״מ", nearbyDistanceLabel(byRoad[0]))
    }

    @Test
    fun nearbyPicksTheAddressWithTheShorterDrive() {
        val pins = listOf(pinAt(beitShemesh, "a"), pinAt(modiin, "a", AddressKind.WORK))
        assertEquals(AddressKind.WORK, nearbyResponders(pins, 31.815, 35.024, roadKm = roadKm).single().kind)
        val onlyModiinKnown = nearbyResponders(pins, 31.815, 35.024, roadKm = mapOf(modiin to 14.0)).single()
        assertEquals(AddressKind.WORK, onlyModiinKnown.kind)
    }

    @Test
    fun peopleWithoutARoadDistanceComeAfterThoseWhoHaveOne() {
        val pins = listOf(pinAt(beitShemesh, "a"), pinAt(modiin, "b"))
        val rows = nearbyResponders(pins, 31.815, 35.024, roadKm = mapOf(modiin to 14.0))
        assertEquals(listOf("b", "a"), rows.map { it.userId })
    }

    @Test
    fun aStraightLineIsLabelledAsOne() {
        val row = nearbyResponders(listOf(pinAt(beitShemesh, "a")), 31.815, 35.024).single()
        assertFalse(row.isRoadKm)
        assertEquals("8.3 ק״מ אווירי", nearbyDistanceLabel(row))
    }

    @Test
    fun measuresEachAddressInRangeOnceNearestFirst() {
        val haifa = MapPoint(32.794, 34.990)
        val pins = listOf(pinAt(modiin, "a"), pinAt(beitShemesh, "b"), pinAt(modiin, "c"), pinAt(haifa, "d"))
        assertEquals(listOf(beitShemesh, modiin), pointsToMeasure(pins, 31.815, 35.024))
    }

    @Test
    fun catalogClustersAtLowZoom() {
        val pins = listOf(
            pin(userId = "1", lat = 32.00, lng = 34.80),
            pin(userId = "2", lat = 32.001, lng = 34.801),
            pin(userId = "3", lat = 33.0, lng = 35.0),
        )
        val (clusters, points) = catalogViewForViewport(pins, ISRAEL_VIEW_BBOX, zoom = 8f)
        assertTrue(clusters.any { it.count >= 2 })
        assertTrue(points.size + clusters.sumOf { it.count } == pins.size)
    }

    @Test
    fun milePostVisibilityGates() {
        assertFalse(shouldShowMilePosts(true, 13f, 10))
        assertTrue(shouldShowMilePosts(true, 14f, 10))
        assertFalse(shouldShowMilePosts(true, 14f, 401))
        assertTrue(shouldShowMilePosts(true, 15f, 401))
        assertFalse(shouldShowMilePosts(false, 15f, 10))
    }

    @Test
    fun livePinFreshness() {
        val recorded = "2026-09-06T05:00:00Z"
        val at = java.time.Instant.parse(recorded).toEpochMilli()
        assertTrue(isLivePinFresh(recorded, at + LIVE_PIN_STALE_AFTER_MS))
        assertFalse(isLivePinFresh(recorded, at + LIVE_PIN_STALE_AFTER_MS + 1))
    }

    @Test
    fun unavailableChrome() {
        val chrome = mapUserPinChrome(
            pin(availability = AvailabilityStatus.UNAVAILABLE, availableFrom = "2026-09-10"),
            today = "2026-09-06",
        )
        assertTrue(chrome.unavailable)
        assertTrue(chrome.tooltip.contains("לא זמין"))
        assertNull(mapAvailabilityHoverLabel(AvailabilityStatus.AVAILABLE, null, "2026-09-06"))
    }

    @Test
    fun eachVisibleStatusHasItsOwnTone() {
        assertEquals(MapUserPinTone.VOLUNTEER, mapUserPinTone(VolunteerStatus.ACTIVE_VOLUNTEER))
        assertEquals(MapUserPinTone.VEHICLE_TRAINING, mapUserPinTone(VolunteerStatus.PERSONAL_VEHICLE_TRAINING))
        assertEquals(MapUserPinTone.PHONE_TRAINING, mapUserPinTone(VolunteerStatus.PHONE_TRAINING))
    }

    @Test
    fun unavailableKeepsTheToneOfTheStatus() {
        val chrome = mapUserPinChrome(
            pin(status = VolunteerStatus.PERSONAL_VEHICLE_TRAINING, availability = AvailabilityStatus.UNAVAILABLE),
            today = "2026-09-06",
        )
        assertTrue(chrome.unavailable)
        assertEquals(MapUserPinTone.VEHICLE_TRAINING, chrome.tone)
    }

    @Test
    fun responderPinLabel() {
        assertEquals("336 · עמרי", mapResponderPinLabel("336", "עמרי"))
        assertEquals("336", mapResponderPinLabel("336", "  "))
    }
}
