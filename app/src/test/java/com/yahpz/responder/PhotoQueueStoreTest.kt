package com.yahpz.responder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.yahpz.domain.EventMediaTakenWhen
import com.yahpz.domain.PhotoUploadOutcome
import com.yahpz.domain.QueuedPhoto
import com.yahpz.domain.QueuedPhotoState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** What happens to the photos on the phone when some of them cannot get through. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhotoQueueStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun signIn() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        YahpazAPI.fakeSignedInSession = FakeSignedInSession("me", ProfileRecord(id = "me"), listOf("volunteer"))
        PhotoQueue.sendPhoto = { PhotoUploadOutcome.TryLater }
        PhotoQueue.init(context)
    }

    @After
    fun signOut() {
        PhotoQueue.photos.value.forEach { PhotoQueue.remove(it.id) }
        PhotoQueue.sendPhoto = YahpazAPI::sendQueuedPhoto
        YahpazAPI.fakeSignedInSession = null
    }

    private fun queue(id: String): File {
        val file = PhotoQueue.newFile(context, id).apply { writeText("photo") }
        val photo = QueuedPhoto(
            id = id,
            userId = "me",
            eventId = "event",
            filePath = file.absolutePath,
            mimeType = "image/jpeg",
            width = 1,
            height = 1,
            takenWhen = EventMediaTakenWhen.BEFORE_TREATMENT,
            caption = null,
            vehicleDigits = emptyList(),
            owner = null,
            queuedAt = System.currentTimeMillis(),
        )
        assertTrue(PhotoQueue.add(photo))
        return file
    }

    @Test
    fun aVideoThatCannotGetThroughDoesNotHoldUpThePhotosBehindIt() = runBlocking {
        val video = queue("video")
        val photo = queue("photo")
        PhotoQueue.sendAll()
        PhotoQueue.sendPhoto = { if (it.id == "video") PhotoUploadOutcome.TryLater else PhotoUploadOutcome.Saved(emptyList()) }

        assertFalse("the video still has to go", PhotoQueue.sendAll())

        assertEquals(listOf("video"), PhotoQueue.photos.value.map { it.id })
        assertEquals(QueuedPhotoState.WAITING, PhotoQueue.photos.value.single().state)
        assertTrue(video.exists())
        assertFalse(photo.exists())
    }

    @Test
    fun aRefusedPhotoStaysOnThePhoneUntilThePersonDecides() = runBlocking {
        val file = queue("refused")
        PhotoQueue.sendAll()
        PhotoQueue.sendPhoto = { PhotoUploadOutcome.Refused("מלא") }

        assertTrue("nothing left that a later try could send", PhotoQueue.sendAll())

        assertEquals(QueuedPhotoState.FAILED, PhotoQueue.photos.value.single().state)
        assertTrue(file.exists())
        PhotoQueue.remove("refused")
        assertFalse(file.exists())
    }
}
