package com.yahpz.responder

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.HttpHeaders
import io.ktor.http.encodedPath
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

/** What [holdRequestsUntilSignedIn] needs to know about the stored sign-in. */
internal interface SignInState {
    /** Returns once the stored sign-in was read, and renewed if it had expired. */
    suspend fun awaitRestored()

    /** The signed-in person's token, or null for a visitor. */
    fun accessToken(): String?

    /** Signed in, but the sign-in could not be renewed without a connection. */
    fun isWaitingForConnection(): Boolean
}

/**
 * Each return to the app reads the stored sign-in again, and for that moment the library sends requests with the
 * public key, as a stranger. The server then refuses them, or worse, answers a read with nothing and a save with
 * success. Such a request waits here for the sign-in and leaves with it. Real visitors still go out as visitors.
 */
internal fun HttpClientConfig<*>.holdRequestsUntilSignedIn(
    publicKey: String,
    signIn: SignInState,
    patience: Duration = 30.seconds,
) {
    val stranger = "Bearer $publicKey"
    install(
        createClientPlugin("HoldRequestsUntilSignedIn") {
            onRequest { request, _ ->
                // Renewing the sign-in is itself a request: holding it would wait forever.
                if (request.url.encodedPath.contains("/auth/v1/")) return@onRequest
                if (request.headers[HttpHeaders.Authorization] != stranger) return@onRequest
                // In the background the sign-in is not read until the app returns; a retry then beats an endless wait.
                withTimeoutOrNull(patience) { signIn.awaitRestored() }
                    ?: throw IOException("The sign-in was not read in time")
                val token = signIn.accessToken()
                if (token != null) {
                    request.headers[HttpHeaders.Authorization] = "Bearer $token"
                } else if (signIn.isWaitingForConnection() && request.url.encodedPath.contains("/rest/v1/")) {
                    throw IOException("The sign-in could not be renewed yet")
                }
            }
        },
    )
}
