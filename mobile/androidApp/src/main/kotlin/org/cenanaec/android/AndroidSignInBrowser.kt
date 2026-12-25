package org.cenanaec.android

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Base64
import org.cenanaec.shared.auth.BrowserProof
import org.cenanaec.shared.auth.SignInBrowser
import java.security.MessageDigest
import java.security.SecureRandom

/** Delegates authorization to the user's system browser. */
internal class AndroidSignInBrowser(private val activity: Activity) : SignInBrowser {
    private var callback: ((String?) -> Unit)? = null
    val pending get() = callback != null

    /** Generates independent state and verifier values and hashes the verifier for PKCE. */
    override fun proof(): BrowserProof {
        val random = SecureRandom()
        val verifier = encode(ByteArray(32).also(random::nextBytes))
        val state = encode(ByteArray(32).also(random::nextBytes))
        val challenge = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        return BrowserProof(verifier, challenge, state)
    }

    /** Opens the authorization request and retains a callback for the active transaction. */
    override fun open(url: String, complete: (String?) -> Unit) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        callback = complete
        try {
            activity.startActivity(intent)
        } catch (failure: android.content.ActivityNotFoundException) {
            callback = null
            throw failure
        }
    }

    /** Delivers a returned URI once. */
    fun complete(uri: String?) {
        val finish = callback
        callback = null
        finish?.invoke(uri)
    }

    /** Releases the callback when the browser is dismissed. */
    override fun cancel() = complete(null)

    /** Encodes random bytes or a digest as unpadded base64url. */
    private fun encode(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}
