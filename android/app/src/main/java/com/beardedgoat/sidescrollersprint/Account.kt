package com.beardedgoat.sidescrollersprint

import android.os.SystemClock
import org.json.JSONObject
import java.net.URLEncoder

/**
 * A random ID from Firebase for this copy of the app, so that a stage name on the leaderboard can
 * have one owner. It is anonymous: there is no email, password or sign-in screen.
 *
 * [load] and [save] keep the key to the account between runs of the app. [clock] is in milliseconds.
 * It isn't the time of day, because people change that.
 */
class Account(
    private val load: () -> String?,
    private val save: (String) -> Unit,
    private val signUpUrl: String = "https://identitytoolkit.googleapis.com/v1/accounts:signUp",
    private val refreshUrl: String = "https://securetoken.googleapis.com/v1/token",
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    /** Proof of who we are. Good for an hour. */
    class Pass(val uid: String, val token: String, val expires: Long)

    private var pass: Pass? = null

    /** Blocks. Throws an IOException if Firebase can't be reached or won't give us one. */
    fun pass(): Pass {
        val now = clock()
        pass?.let { if (now < it.expires) return it }
        return (load()?.let { refresh(it, now) } ?: signUp(now)).also { pass = it }
    }

    /** Gets a new pass the next time, for the same account. For when the database doesn't accept this one. */
    fun renew() {
        pass = null
    }

    private fun refresh(key: String, now: Long): Pass? {
        val form = "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(key, "UTF-8")
        val answer = try {
            JSONObject(Http.request("POST", "$refreshUrl?key=$API_KEY", form, "application/x-www-form-urlencoded"))
        } catch (e: Http.Refused) {
            if (e.code == 400) return null // the account is gone, so make a new one
            throw e
        }
        save(answer.getString("refresh_token"))
        return Pass(answer.getString("user_id"), answer.getString("id_token"), expiry(answer.getString("expires_in"), now))
    }

    private fun signUp(now: Long): Pass {
        val answer = JSONObject(Http.request("POST", "$signUpUrl?key=$API_KEY", """{"returnSecureToken":true}"""))
        save(answer.getString("refreshToken"))
        return Pass(answer.getString("localId"), answer.getString("idToken"), expiry(answer.getString("expiresIn"), now))
    }

    /** A few minutes early, so that it doesn't run out on the way. */
    private fun expiry(seconds: String, now: Long) = now + (seconds.toLong() - 300) * 1000

    private companion object {
        /** Says which Firebase project this is. Not a secret: every Firebase web page and app shows its own. */
        const val API_KEY = "AIzaSyCiRUZZsaBiGKyYGlGc4coI14MG23bzT3g"
    }
}
