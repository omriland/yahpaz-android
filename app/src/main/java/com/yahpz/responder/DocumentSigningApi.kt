package com.yahpz.responder

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.yahpz.domain.DRAWN_SIGNATURE
import com.yahpz.domain.DocumentSigner
import com.yahpz.domain.OwnSignature
import com.yahpz.domain.SigningDocument
import com.yahpz.domain.SigningRequestSummary
import com.yahpz.domain.TYPED_SIGNATURE
import com.yahpz.domain.myDocuments
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class DocumentRow(
    val id: String,
    val name: String,
    val kind: String,
    @SerialName("storage_path") val storagePath: String? = null,
    @SerialName("body_text") val bodyText: String? = null,
    @SerialName("is_mandatory") val mandatory: Boolean,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("audience_kind") val audienceKind: String,
) {
    fun toDocument() = SigningDocument(id, name, kind, storagePath, bodyText, mandatory, dueDate, audienceKind)
}

@Serializable
private data class AudienceRow(@SerialName("document_id") val documentId: String)

@Serializable
private data class OwnSignatureRow(
    @SerialName("document_id") val documentId: String,
    @SerialName("signed_at") val signedAt: String,
    @SerialName("signature_kind") val kind: String,
    @SerialName("signature_text") val text: String? = null,
    @SerialName("signature_storage_path") val storagePath: String? = null,
)

@Serializable
private data class SignatureIdRow(val id: String)

@Serializable
private data class ReportSignersCall(@SerialName("p_document_id") val documentId: String)

@Serializable
private data class SignerRow(
    @SerialName("user_id") val userId: String,
    @SerialName("full_name") val name: String,
    val callsign: String? = null,
    @SerialName("signed_at") val signedAt: String? = null,
)

@Serializable
private data class RequestSummaryRow(
    @SerialName("document_id") val id: String,
    val name: String,
    val kind: String,
    @SerialName("is_mandatory") val mandatory: Boolean,
    @SerialName("is_published") val published: Boolean,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("audience_size") val asked: Int,
    @SerialName("signed_count") val signed: Int,
    @SerialName("overdue_count") val overdue: Int,
)

/** The time, the name and the או״ק of a signature are set by the server. */
@Serializable
data class SignatureRow(
    val id: String,
    @SerialName("document_id") val documentId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("signature_kind") val kind: String,
    @SerialName("signature_text") val text: String?,
    @SerialName("signature_storage_path") val storagePath: String?,
)

/** What a person signs with. */
sealed interface SignatureInput {
    class Drawn(val png: ByteArray) : SignatureInput
    data class Typed(val name: String) : SignatureInput
}

enum class SignatureSave { SAVED, ALREADY_SIGNED, FAILED }

/** Where signatures are kept. Every call throws when it fails. */
interface SignatureStore {
    suspend fun upload(path: String, png: ByteArray)
    suspend fun insert(row: SignatureRow)
    suspend fun ownSignatureId(documentId: String, userId: String): String?
    suspend fun remove(path: String)
}

/**
 * A drawn signature is two writes: its image, then its row. A failed answer may hide a row that was saved, and the
 * document may have been signed on the website meanwhile, so the row is looked up before the image is removed.
 */
internal suspend fun SignatureStore.save(documentId: String, userId: String, input: SignatureInput): SignatureSave {
    val id = UUID.randomUUID().toString()
    val path = "$id.png".takeIf { input is SignatureInput.Drawn }
    if (input is SignatureInput.Drawn && attempt { upload("$id.png", input.png) } == null) return SignatureSave.FAILED
    val row = when (input) {
        is SignatureInput.Drawn -> SignatureRow(id, documentId, userId, DRAWN_SIGNATURE, null, path)
        is SignatureInput.Typed -> SignatureRow(id, documentId, userId, TYPED_SIGNATURE, input.name.trim(), null)
    }
    if (attempt { insert(row) } != null) return SignatureSave.SAVED
    val saved = attempt { ownSignatureId(documentId, userId) }
    if (saved == id) return SignatureSave.SAVED
    if (path != null) attempt { remove(path) }
    return if (saved == null) SignatureSave.FAILED else SignatureSave.ALREADY_SIGNED
}

/** The result, or null when the call failed. */
internal suspend fun <T : Any> attempt(call: suspend () -> T?): T? = try {
    call()
} catch (error: CancellationException) {
    throw error
} catch (_: Exception) {
    null
}

object DocumentsApi : SignatureStore {
    private const val DOCUMENT_COLUMNS = "id, name, kind, storage_path, body_text, is_mandatory, due_date, audience_kind"
    private const val PDF_FOLDER = "signing_documents"

    private val client get() = YahpazAPI.client
    private val signatureFiles get() = client.storage.from("document-signatures")
    private var pdfFolder: File? = null

    fun init(context: Context) {
        pdfFolder = File(context.cacheDir, PDF_FOLDER)
    }

    /** Someone else may sign in on this phone next. */
    fun forgetFiles() {
        pdfFolder?.deleteRecursively()
    }

    /** What the person must sign, or null when it is unknown. Whoever views as somebody else can't sign, so isn't held. */
    suspend fun pendingMandatory(): List<SigningDocument>? = coroutineScope {
        if (YahpazAPI.fakeSignedInSession != null) return@coroutineScope null
        val viewAs = async { attempt { client.postgrest.rpc("is_document_signing_view_as_caller").decodeAs<Boolean>() } }
        val pending = async { attempt { client.postgrest.rpc("pending_mandatory_documents").decodeList<DocumentRow>() } }
        when (viewAs.await()) {
            null -> null
            true -> emptyList()
            false -> pending.await()?.map { it.toDocument() }
        }
    }

    suspend fun mine(userId: String): List<SigningDocument> = coroutineScope {
        if (YahpazAPI.fakeSignedInSession != null) return@coroutineScope emptyList()
        val published = async {
            client.from("documents").select(Columns.raw(DOCUMENT_COLUMNS)) {
                filter { eq("is_published", true) }
                order("published_at", Order.DESCENDING)
            }.decodeList<DocumentRow>()
        }
        val chosen = async {
            client.from("document_audience").select(Columns.raw("document_id")) {
                filter { eq("user_id", userId) }
            }.decodeList<AudienceRow>()
        }
        val signatures = async {
            client.from("document_signatures").select(
                Columns.raw("document_id, signed_at, signature_kind, signature_text, signature_storage_path"),
            ) {
                filter { eq("user_id", userId) }
            }.decodeList<OwnSignatureRow>()
        }
        myDocuments(
            published = published.await().map { it.toDocument() },
            chosenIds = chosen.await().map { it.documentId }.toSet(),
            signatures = signatures.await().associate { it.documentId to OwnSignature(it.signedAt, it.kind, it.text, it.storagePath) },
        )
    }

    /** The document's file on this phone. A published document never changes, so one download is enough. */
    suspend fun pdfFile(document: SigningDocument): File? = withContext(Dispatchers.IO) {
        val path = document.storagePath ?: return@withContext null
        val folder = pdfFolder ?: return@withContext null
        val file = File(folder, "${document.id}.pdf")
        if (file.exists()) return@withContext file
        attempt {
            val bytes = client.storage.from("documents").downloadAuthenticated(path)
            folder.mkdirs()
            val partial = File.createTempFile("partial", null, folder)
            partial.writeBytes(bytes)
            file.takeIf { partial.renameTo(it) }
        }
    }

    suspend fun signatureImage(path: String): Bitmap? = withContext(Dispatchers.IO) {
        attempt {
            val bytes = signatureFiles.downloadAuthenticated(path)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }

    override suspend fun upload(path: String, png: ByteArray) {
        signatureFiles.upload(path, png) {
            upsert = false
            contentType = ContentType.Image.PNG
        }
    }

    override suspend fun insert(row: SignatureRow) {
        client.from("document_signatures").insert(row)
    }

    override suspend fun ownSignatureId(documentId: String, userId: String): String? =
        client.from("document_signatures").select(Columns.raw("id")) {
            filter {
                eq("document_id", documentId)
                eq("user_id", userId)
            }
        }.decodeList<SignatureIdRow>().firstOrNull()?.id

    override suspend fun remove(path: String) = signatureFiles.delete(path)

    // ---------- managers ----------

    suspend fun requests(): List<SigningRequestSummary> =
        client.postgrest.rpc("report_document_status_summary").decodeList<RequestSummaryRow>().map {
            SigningRequestSummary(it.id, it.name, it.kind, it.mandatory, it.published, it.dueDate, it.asked, it.signed, it.overdue)
        }

    suspend fun signers(documentId: String): List<DocumentSigner> =
        client.postgrest.rpc("report_document_signatures", ReportSignersCall(documentId)).decodeList<SignerRow>().map {
            DocumentSigner(it.userId, it.name, it.callsign.orEmpty(), it.signedAt)
        }
}
