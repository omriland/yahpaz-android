package com.yahpz.responder

import android.content.Context
import android.content.SharedPreferences
import com.yahpz.domain.DRAWN_SIGNATURE
import com.yahpz.domain.OwnSignature
import com.yahpz.domain.Postponements
import com.yahpz.domain.SIGNATURE_ALREADY_THERE
import com.yahpz.domain.SIGNATURE_SAVED
import com.yahpz.domain.SIGNATURE_SAVE_FAILED
import com.yahpz.domain.SigningDocument
import com.yahpz.domain.SigningState
import com.yahpz.domain.TYPED_SIGNATURE
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Remembers on this phone which documents were postponed and until when, for each person who signs in here. */
object PostponementStore {
    private const val PREFS = "yahpaz_signing_postponed"
    private const val PARTS = "="
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun read(userId: String): Postponements = prefs?.getStringSet(userId, null).orEmpty().mapNotNull { entry ->
        entry.substringAfter(PARTS).toLongOrNull()?.let { entry.substringBefore(PARTS) to it }
    }.toMap()

    fun write(userId: String, postponements: Postponements) {
        prefs?.edit()?.putStringSet(userId, postponements.map { (id, until) -> "$id$PARTS$until" }.toSet())?.apply()
    }
}

/** Keeps the person's documents up to date in the app's state, and signs them. */
class SigningController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<AppUiState>,
    private val store: SignatureStore = DocumentsApi,
    private val toast: (String) -> Unit,
) {
    private val loading = Mutex()
    private val loadingMine = Mutex()
    private var ownerId: String? = null
    private var expiry: Job? = null

    private fun change(next: SigningState.() -> SigningState) = state.update { it.copy(signing = it.signing.next()) }

    /**
     * At start, whoever has something to sign sees it before anything else. After that the screens are already in use,
     * and [OpenSigningWhenFree] opens it once nobody is in the middle of a form.
     */
    suspend fun start(userId: String) {
        if (ownerId != userId) {
            ownerId = userId
            state.update { it.copy(signing = SigningState(postponements = PostponementStore.read(userId)), myDocuments = null) }
        }
        scope.launch { reloadMine() }
        reloadPending()
        if (state.value.booting) open()
    }

    fun stop() {
        ownerId = null
        expiry?.cancel()
        DocumentsApi.forgetFiles()
        state.update { it.copy(signing = SigningState(), myDocuments = null, myDocumentsFailed = false) }
    }

    suspend fun refresh() = coroutineScope {
        launch { reloadMine() }
        reloadPending()
    }

    private suspend fun reloadPending() = loading.withLock {
        val userId = ownerId ?: return
        val pending = if (state.value.impersonating) emptyList() else DocumentsApi.pendingMandatory()
        if (ownerId != userId) return
        change { loaded(pending) }
        checkTime()
    }

    /** One at a time. An answer that left before a signature was saved must not take the signature back. */
    suspend fun reloadMine() = loadingMine.withLock {
        val userId = ownerId ?: return
        val mine = attempt { DocumentsApi.mine(userId) }
        if (ownerId != userId) return
        state.update { it.copy(myDocuments = mine?.keepingSigned(it) ?: it.myDocuments, myDocumentsFailed = mine == null) }
    }

    /** Ends a postponement whose two hours passed, now or when they will. */
    private fun checkTime() {
        val now = System.currentTimeMillis()
        change { copy(nowMs = now) }
        expiry?.cancel()
        val until = state.value.signing.postponedUntilMs ?: return
        expiry = scope.launch {
            delay(until - now)
            checkTime()
        }
    }

    fun open() = change { opened() }

    fun resume() = change { resumed() }

    fun leave() = change { left() }

    fun skip(document: SigningDocument) = change { skipped(document.id) }

    fun postpone() {
        val userId = ownerId ?: return
        change { postponed(System.currentTimeMillis()) }
        PostponementStore.write(userId, state.value.signing.postponements)
        checkTime()
    }

    /** What went wrong, or null. Runs to its end even when the screen is left or turned meanwhile. */
    suspend fun sign(document: SigningDocument, input: SignatureInput): String? = scope.async {
        val userId = ownerId ?: return@async SIGNATURE_SAVE_FAILED
        val result = store.save(document.id, userId, input)
        if (result == SignatureSave.FAILED) return@async SIGNATURE_SAVE_FAILED
        if (ownerId != userId) return@async null
        state.update { it.copy(signing = it.signing.signed(document.id), myDocuments = it.myDocuments?.signedNow(document.id, input)) }
        toast(if (result == SignatureSave.SAVED) SIGNATURE_SAVED else SIGNATURE_ALREADY_THERE)
        scope.launch { reloadMine() }
        null
    }.await()
}

private fun List<SigningDocument>.keepingSigned(known: AppUiState): List<SigningDocument> = map { document ->
    if (document.isSigned || document.id !in known.signing.signedIds) return@map document
    document.copy(signature = known.myDocuments?.firstOrNull { it.id == document.id }?.signature)
}.sortedBy { it.isSigned }

/** What the list shows until the server's own time of the signature arrives. */
private fun List<SigningDocument>.signedNow(documentId: String, input: SignatureInput): List<SigningDocument> = map {
    if (it.id != documentId) return@map it
    val now = Instant.now().toString()
    it.copy(
        signature = when (input) {
            is SignatureInput.Drawn -> OwnSignature(now, DRAWN_SIGNATURE)
            is SignatureInput.Typed -> OwnSignature(now, TYPED_SIGNATURE, input.name.trim())
        },
    )
}.sortedBy { it.isSigned }
