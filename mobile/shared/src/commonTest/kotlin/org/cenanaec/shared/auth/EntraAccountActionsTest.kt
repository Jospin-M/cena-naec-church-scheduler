package org.cenanaec.shared.auth

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Verifies native account flows against recorded shapes of Entra responses. */
class EntraAccountActionsTest {
    /** Sign-up submits profile attributes, requests email verification, and completes only after code verification. */
    @Test
    fun signUpRequiresVerificationBeforeCompletion() = runTest {
        val requests = mutableListOf<Pair<String, Map<String, String>>>()
        val actions = accountActions(requests, """
            {"continuation_token":"started"}
        """, """
            {"challenge_type":"oob","continuation_token":"challenge"}
        """, """
            {"continuation_token":"verified"}
        """)
        val step = assertIs<AccountStep.EmailCode>(
            actions.signUp("person@example.test", "example-password", "Alex", "Lee", "+17805550196"),
        )
        assertEquals(AccountFlow.SignUp, step.flow)
        assertEquals(AccountStep.Complete, actions.verify(step, "123456"))
        assertEquals(listOf("signup/v1.0/start", "signup/v1.0/challenge", "signup/v1.0/continue"), requests.map { it.first })
        assertTrue(requests.first().second.getValue("attributes").contains("Alex Lee"))
        assertEquals(mapOf("continuation_token" to "challenge", "grant_type" to "oob", "oob" to "123456"), requests.last().second)
    }

    /** Recovery keeps the current challenge after an incorrect code and polls for a confirmed password change. */
    @Test
    fun recoveryRetriesCodeAndWaitsForProviderConfirmation() = runTest {
        val requests = mutableListOf<Pair<String, Map<String, String>>>()
        val actions = accountActions(
            requests,
            """{"continuation_token":"started"}""",
            """{"challenge_type":"oob","continuation_token":"email"}""",
            """{"error":"invalid_grant","suberror":"invalid_oob_value"}""",
            """{"continuation_token":"verified"}""",
            """{"continuation_token":"submitted","poll_interval":2}""",
            """{"status":"in_progress"}""",
            """{"status":"succeeded"}""",
        )
        val code = assertIs<AccountStep.EmailCode>(actions.recover("person@example.test"))
        assertIs<AccountStep.Retry>(actions.verify(code, "111111"))
        val password = assertIs<AccountStep.NewPassword>(actions.verify(code, "222222"))
        assertEquals(AccountStep.Complete, actions.reset(password, "new-example-password"))
        assertEquals(2, requests.count { it.first.endsWith("/poll_completion") })
        assertEquals("submitted", requests.last().second.getValue("continuation_token"))
        assertEquals("new-example-password", requests.single { it.first.endsWith("/submit") }.second["new_password"])
    }

    /** An unsupported native challenge uses the hosted flow without submitting further credentials. */
    @Test
    fun recoveryCanHandOffToTheBrowser() = runTest {
        val requests = mutableListOf<Pair<String, Map<String, String>>>()
        val actions = accountActions(requests, """{"challenge_type":"redirect"}""")
        assertEquals(AccountStep.UseBrowser, actions.recover("person@example.test"))
        assertEquals(listOf("resetpassword/v1.0/start"), requests.map { it.first })
    }

    /**
     * Supplies sequential fixture responses and captures form requests for assertions.
     * @param requests Capture list owned by the test.
     * @param responses JSON fixtures in provider request order.
     * @return Account client with a deterministic in-memory transport.
     */
    private fun accountActions(
        requests: MutableList<Pair<String, Map<String, String>>>,
        vararg responses: String,
    ): EntraAccountActions {
        val fixtures = responses.iterator()
        return EntraAccountActions { path, fields ->
            requests += path to fields.toMap()
            Json.parseToJsonElement(fixtures.next()).jsonObject
        }
    }
}
