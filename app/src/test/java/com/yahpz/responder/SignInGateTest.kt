package com.yahpz.responder

import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.http.HttpHeaders
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SignInGateTest {
    private class StoredSignIn(var token: String?, var waiting: Boolean = false) : SignInState {
        val restored = CompletableDeferred<Unit>()
        override suspend fun awaitRestored() = restored.await()
        override fun accessToken() = token.takeIf { restored.isCompleted }
        override fun isWaitingForConnection() = waiting
    }

    private val sentAs = mutableListOf<String?>()

    private fun client(signIn: SignInState, patience: Duration = 30.seconds) = HttpClient(
        MockEngine { request ->
            sentAs += request.headers[HttpHeaders.Authorization]
            respondOk()
        },
    ) { holdRequestsUntilSignedIn("public", signIn, patience) }

    private suspend fun HttpClient.send(path: String, bearer: String = "public") =
        post("https://example.test$path") { header(HttpHeaders.Authorization, "Bearer $bearer") }

    @Test
    fun aRequestMadeWhileTheSignInIsReadWaitsAndLeavesAsThePerson() = runBlocking {
        val signIn = StoredSignIn("person")
        val client = client(signIn)
        val answer = async(start = CoroutineStart.UNDISPATCHED) { client.send("/rest/v1/rpc/my_current_shift") }
        repeat(20) { yield() }
        assertEquals(emptyList<String?>(), sentAs)
        signIn.restored.complete(Unit)
        withTimeout(5_000) { answer.await() }
        assertEquals(listOf<String?>("Bearer person"), sentAs)
    }

    @Test
    fun renewingTheSignInIsNeverHeld() = runBlocking {
        withTimeout(5_000) { client(StoredSignIn("person")).send("/auth/v1/token") }
        assertEquals(listOf<String?>("Bearer public"), sentAs)
    }

    @Test
    fun aRequestThatAlreadyCarriesThePersonIsNotHeld() = runBlocking {
        withTimeout(5_000) { client(StoredSignIn("other")).send("/rest/v1/events", bearer = "person") }
        assertEquals(listOf<String?>("Bearer person"), sentAs)
    }

    @Test
    fun aVisitorStillGoesOutAsAVisitor() = runBlocking {
        val signedOut = StoredSignIn(null).apply { restored.complete(Unit) }
        withTimeout(5_000) { client(signedOut).send("/functions/v1/responder-track") }
        assertEquals(listOf<String?>("Bearer public"), sentAs)
    }

    @Test
    fun aSignInThatCannotBeRenewedFailsLikeNoConnectionInsteadOfSavingNothing() {
        val offline = StoredSignIn(null, waiting = true).apply { restored.complete(Unit) }
        val error = assertThrows(Exception::class.java) {
            runBlocking { withTimeout(5_000) { client(offline).send("/rest/v1/events") } }
        }
        assertEquals(true, error is IOException && error.isNetworkFailure())
        assertEquals(emptyList<String?>(), sentAs)
    }

    @Test
    fun aSignInThatIsNeverReadFailsLikeNoConnection() {
        val error = assertThrows(Exception::class.java) {
            runBlocking { client(StoredSignIn("person"), patience = 50.milliseconds).send("/rest/v1/events") }
        }
        assertEquals(true, error.isNetworkFailure())
        assertEquals(emptyList<String?>(), sentAs)
    }

    /** The library's own request, so a change in how it signs strangers does not pass unseen. */
    @OptIn(SupabaseInternal::class)
    @Test
    fun theLibrarysOwnStrangerRequestIsCaught() = runBlocking {
        val signIn = StoredSignIn("person").apply { restored.complete(Unit) }
        val supabase = createSupabaseClient("https://example.test", "public") {
            httpEngine = MockEngine { request ->
                sentAs += request.headers[HttpHeaders.Authorization]
                respondOk("[]")
            }
            httpConfig { holdRequestsUntilSignedIn("public", signIn) }
            install(Postgrest)
        }
        withTimeout(5_000) { supabase.postgrest.rpc("my_current_shift") }
        assertEquals(listOf<String?>("Bearer person"), sentAs)
    }
}
