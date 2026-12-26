package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoQueueTest {
    private val now = 1_800_000_000_000L

    private fun photo(id: String, state: QueuedPhotoState = QueuedPhotoState.WAITING, userId: String = "me") = QueuedPhoto(
        id = id,
        userId = userId,
        eventId = "event",
        filePath = "/photos/$id.jpg",
        mimeType = "image/jpeg",
        width = 10,
        height = 10,
        takenWhen = EventMediaTakenWhen.BEFORE_TREATMENT,
        caption = null,
        vehicleDigits = listOf("1234567"),
        owner = null,
        queuedAt = now,
        state = state,
    )

    @Test
    fun sendsOnlyThePersonsOwnPhotosThatDidNotFail() {
        val queue = listOf(
            photo("other", userId = "someone-else"),
            photo("failed", QueuedPhotoState.FAILED),
            photo("cut-off", QueuedPhotoState.UPLOADING),
            photo("waiting"),
        )
        assertEquals("cut-off", nextQueuedPhoto(queue, "me", tried = emptySet())?.id)
        assertEquals("waiting", nextQueuedPhoto(queue, "me", tried = setOf("cut-off"))?.id)
        assertNull(nextQueuedPhoto(queue, "me", tried = setOf("cut-off", "waiting")))
    }

    @Test
    fun aSavedPhotoWithItsVehicleLeavesTheQueue() {
        assertNull(settleQueuedPhoto(photo("a"), PhotoUploadOutcome.Saved(emptyList()), now))
    }

    @Test
    fun aSavedPhotoWaitsForAVehicleThatIsNotSavedYet() {
        val settled = settleQueuedPhoto(photo("a"), PhotoUploadOutcome.Saved(listOf("7654321")), now)
        assertEquals(QueuedPhotoState.LINKING, settled?.state)
        assertEquals(listOf("7654321"), settled?.vehicleDigits)
    }

    @Test
    fun aVehicleThatNeverComesIsGivenUpAfterTwoWeeks() {
        val twoWeeksLater = now + 14L * 24 * 60 * 60 * 1000
        assertNull(settleQueuedPhoto(photo("a"), PhotoUploadOutcome.Saved(listOf("7654321")), twoWeeksLater))
    }

    @Test
    fun noSignalKeepsThePhotoWaiting() {
        val settled = settleQueuedPhoto(photo("a", QueuedPhotoState.UPLOADING), PhotoUploadOutcome.TryLater, now)
        assertEquals(QueuedPhotoState.WAITING, settled?.state)
        val linking = photo("b", QueuedPhotoState.LINKING)
        assertEquals(linking, settleQueuedPhoto(linking, PhotoUploadOutcome.TryLater, now))
    }

    @Test
    fun aRefusalIsShownOnThePhoto() {
        val settled = settleQueuedPhoto(photo("a"), PhotoUploadOutcome.Refused("מלא"), now)
        assertEquals(QueuedPhotoState.FAILED, settled?.state)
        assertEquals("מלא", settled?.error)
    }

    @Test
    fun aRefusedVehicleLinkDoesNotTurnAnUploadedPhotoIntoAFailure() {
        assertNull(settleQueuedPhoto(photo("a", QueuedPhotoState.LINKING), PhotoUploadOutcome.Refused("x"), now))
    }

    @Test
    fun remembersVehiclesByPlateDigits() {
        val saved = listOf(EventMediaPlateOption("row", "12-345-67", null, null, null))
        val chosen = listOf(formVehicleKey("1234567"), "row", "gone", formVehicleKey("7654321"))
        assertEquals(listOf("1234567", "7654321"), chosenVehicleDigits(chosen, saved))
    }
}
