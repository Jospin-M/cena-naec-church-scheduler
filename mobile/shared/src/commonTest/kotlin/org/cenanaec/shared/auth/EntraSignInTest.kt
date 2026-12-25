package org.cenanaec.shared.auth

import io.ktor.http.Url
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class EntraSignInTest {
    private val config = EntraConfiguration("00000000-0000-0000-0000-000000000001")
    private val proof = BrowserProof("private-verifier", "public-challenge", "request-state")

    /** Checks the hosted request uses the mobile callback and scheduling scope. */
    @Test
    fun browserRequestUsesSchedulingScopeAndPkce() {
        val auth = EntraSignIn(config)
        try {
            val request = Url(auth.authorizationUrl(proof))
            assertEquals("cenacustomersca.ciamlogin.com", request.host)
            assertEquals(MOBILE_REDIRECT_URI, request.parameters["redirect_uri"])
            assertEquals(config.clientId, request.parameters["client_id"])
            assertEquals("${config.scope} openid", request.parameters["scope"])
            assertEquals("S256", request.parameters["code_challenge_method"])
            assertEquals(proof.challenge, request.parameters["code_challenge"])
            assertEquals(proof.state, request.parameters["state"])
            assertEquals(null, request.parameters["code_verifier"])
        } finally {
            auth.close()
        }
    }

    /** Rejects unbound callbacks before attempting an authorization-code exchange. */
    @Test
    fun rejectsWrongStateDuplicateStateAndWrongCallbackTarget() = runTest {
        val auth = EntraSignIn(config)
        try {
            val callbacks = listOf(
                "$MOBILE_REDIRECT_URI?code=some-code&state=wrong",
                "$MOBILE_REDIRECT_URI?code=some-code&state=${proof.state}&state=wrong",
                "org.cenanaec.app://untrusted/callback?code=some-code&state=${proof.state}",
                "$MOBILE_REDIRECT_URI?state=${proof.state}",
            )
            callbacks.forEach { assertEquals(SignInResult.Failed, auth.complete(it, proof)) }
        } finally {
            auth.close()
        }
    }
}
