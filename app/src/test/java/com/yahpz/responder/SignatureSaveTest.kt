package com.yahpz.responder

import com.yahpz.domain.DOCUMENT_KIND
import com.yahpz.domain.SIGNATURE_ALREADY_THERE
import com.yahpz.domain.SIGNATURE_SAVED
import com.yahpz.domain.SIGNATURE_SAVE_FAILED
import com.yahpz.domain.SigningDocument
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** One signature for a person and a document, like the server. Each step can be made to fail. */
private class FakeStore : SignatureStore {
    val files = mutableSetOf<String>()
    var row: SignatureRow? = null
    var uploadFails = false
    var insertFails = false

    /** The row is saved and the answer never arrives. */
    var answerLost = false
    var lookupFails = false

    override suspend fun upload(path: String, png: ByteArray) {
        if (uploadFails) throw IOException()
        files += path
    }

    override suspend fun insert(row: SignatureRow) {
        if (insertFails || this.row != null) throw IOException()
        this.row = row
        if (answerLost) throw IOException()
    }

    override suspend fun ownSignatureId(documentId: String, userId: String): String? =
        if (lookupFails) throw IOException() else row?.id

    override suspend fun remove(path: String) {
        // The server refuses to delete the image of a saved signature.
        if (row?.storagePath == path) throw IOException()
        files -= path
    }
}

class SignatureSaveTest {
    private val store = FakeStore()
    private val drawn = SignatureInput.Drawn(byteArrayOf(1))
    private val onWebsite = SignatureRow("web", "doc", "me", "drawn", null, "web.png")
    private fun save(input: SignatureInput = drawn) = runBlocking { store.save("doc", "me", input) }

    @Before
    fun signIn() {
        YahpazAPI.fakeSignedInSession = FakeSignedInSession(GalleryFixtures.ME, GalleryFixtures.profile, listOf("responder"))
    }

    @After
    fun signOut() {
        YahpazAPI.fakeSignedInSession = null
    }

    @Test
    fun aDrawnSignatureSavesItsImageAndThenItsRow() {
        assertEquals(SignatureSave.SAVED, save())
        val row = store.row!!
        assertEquals("${row.id}.png", row.storagePath)
        assertEquals(setOf("${row.id}.png"), store.files)
        assertNull(row.text)
    }

    @Test
    fun aTypedSignatureIsTrimmedAndHasNoImage() {
        assertEquals(SignatureSave.SAVED, save(SignatureInput.Typed("  נועה כהן ")))
        assertEquals("נועה כהן", store.row?.text)
        assertTrue(store.files.isEmpty())
    }

    @Test
    fun aFailedImageSavesNoRow() {
        store.uploadFails = true
        assertEquals(SignatureSave.FAILED, save())
        assertNull(store.row)
    }

    @Test
    fun aFailedRowLeavesNoImageBehind() {
        store.insertFails = true
        assertEquals(SignatureSave.FAILED, save())
        assertTrue(store.files.isEmpty())
    }

    @Test
    fun aLostAnswerStillCountsAsSaved() {
        store.answerLost = true
        assertEquals(SignatureSave.SAVED, save())
        assertEquals(1, store.files.size)
    }

    @Test
    fun aConnectionThatDropsNeverDeletesASavedSignatureAndTheNextTryFindsIt() {
        store.answerLost = true
        store.lookupFails = true
        assertEquals(SignatureSave.FAILED, save())
        assertTrue(store.row!!.storagePath in store.files)
        store.lookupFails = false
        assertEquals(SignatureSave.ALREADY_SIGNED, save())
        assertEquals(1, store.files.size)
    }

    @Test
    fun aDocumentSignedOnTheWebsiteKeepsThatSignature() {
        store.row = onWebsite
        assertEquals(SignatureSave.ALREADY_SIGNED, save())
        assertEquals(onWebsite, store.row)
        assertTrue(store.files.isEmpty())
        assertEquals(SignatureSave.ALREADY_SIGNED, save(SignatureInput.Typed("נועה")))
    }

    // ---------- the app's state around it ----------

    private val document = SigningDocument("doc", "נוהל", DOCUMENT_KIND)
    private val state = MutableStateFlow(AppUiState())
    private var toast: String? = null
    private val controller = SigningController(CoroutineScope(Dispatchers.Unconfined), state, store) { toast = it }

    private fun openGate() = runBlocking {
        controller.start(GalleryFixtures.ME)
        state.value = state.value.copy(signing = state.value.signing.loaded(listOf(document)), myDocuments = listOf(document))
        controller.open()
    }

    private fun sign() = runBlocking { controller.sign(document, drawn) }

    @Test
    fun signingOpensTheAppAndSaysSo() {
        openGate()
        assertTrue(state.value.signing.isOpen)
        assertNull(sign())
        assertFalse(state.value.signing.isOpen)
        assertEquals(SIGNATURE_SAVED, toast)
    }

    @Test
    fun aFailedSaveKeepsTheDocumentWaiting() {
        openGate()
        store.insertFails = true
        assertEquals(SIGNATURE_SAVE_FAILED, sign())
        assertTrue(state.value.signing.isOpen)
        assertNull(toast)
    }

    @Test
    fun aDocumentAlreadySignedOnTheWebsiteAlsoOpensTheApp() {
        openGate()
        store.row = onWebsite
        assertNull(sign())
        assertFalse(state.value.signing.isOpen)
        assertEquals(SIGNATURE_ALREADY_THERE, toast)
    }

    @Test
    fun postponingOpensTheAppAndSigningOutForgetsIt() {
        openGate()
        controller.postpone()
        assertFalse(state.value.signing.isOpen)
        assertTrue(state.value.signing.postponedUntilMs != null)
        controller.resume()
        assertTrue(state.value.signing.canLeave)
        controller.stop()
        assertEquals(AppUiState().signing, state.value.signing)
    }

    /** After sign-in the screens are already in use, so a document waits until nobody is in a form. */
    @Test
    fun onlyAStartingAppOpensTheSigningByItself() {
        fun startWhile(booting: Boolean): Boolean {
            controller.stop()
            state.value = AppUiState(booting = booting, signing = state.value.signing)
            runBlocking { controller.start(GalleryFixtures.ME) }
            state.value = state.value.copy(signing = state.value.signing.loaded(listOf(document)))
            runBlocking { controller.start(GalleryFixtures.ME) }
            return state.value.signing.isOpen
        }
        assertTrue(startWhile(booting = true))
        assertFalse(startWhile(booting = false))
    }
}
