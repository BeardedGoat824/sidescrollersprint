package com.beardedgoat.sidescrollersprint

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.URLEncoder
import java.text.Normalizer
import kotlin.math.min

/**
 * The global high scores, in a Firebase database: carnival/NAME = {name, score, timestamp, uid}. Uses
 * Firebase's plain web address API, so the app needs no Firebase library.
 *
 * The Android game has its own list, as the "scores" list next to it is full of scores from a 3D
 * version of the web game. That one counted the distance, so its scores run into the thousands.
 *
 * A name belongs to the first [account] that saves a score under it. The rules in
 * firebase/database.rules.json make the database insist on that too.
 *
 * Every function here blocks, so call them off the main thread. They throw [IOException] when
 * the phone is offline or the server says no.
 */
class Leaderboard(
    private val account: Account,
    private val baseUrl: String = "https://game-dd2e6-default-rtdb.firebaseio.com",
) {
    data class Entry(val name: String, val score: Int)

    /** Somebody else has saved scores under this name. */
    class NameTaken : Exception()

    fun top(count: Int): List<Entry> {
        val body = try {
            Http.request("GET", "$baseUrl/$LIST.json?orderBy=%22score%22&limitToLast=$count")
        } catch (e: Http.Refused) {
            // Firebase only sorts for us if the database has an index on "score". If it hasn't,
            // it answers 400, so get the scores unsorted instead.
            if (e.code != 400) throw e
            Http.request("GET", "$baseUrl/$LIST.json")
        }
        return parse(body).take(count)
    }

    /** The best score this player has saved online under [name], or null if there is none. */
    fun best(name: String): Int? {
        val saved = saved(name) ?: return null
        if (!saved.belongsTo(account.pass())) return null
        return saved.optDouble("score").takeUnless { it.isNaN() }?.toInt()
    }

    /** Saves [score] under [name], unless a better or equal one is already there. Throws [NameTaken]. */
    fun submit(name: String, score: Int) {
        if (score < 1) return
        try {
            offer(name, score)
        } catch (e: Http.Refused) {
            // The database says the same to a pass that is no longer good as to somebody who was a
            // moment too late to claim a name. So look again, once, with a new pass.
            if (e.code != 401 && e.code != 403) throw e
            account.renew()
            offer(name, score)
        }
    }

    private fun offer(name: String, score: Int) {
        val key = keyFor(name) ?: return
        val saved = saved(name)
        val pass = account.pass()
        if (saved != null && !saved.belongsTo(pass)) throw NameTaken()
        val points = min(score, HIGHEST)
        if (saved != null && points <= saved.optDouble("score", 0.0)) return
        val body = JSONObject().put("name", clean(name)).put("score", points).put("uid", pass.uid)
            .put("timestamp", JSONObject().put(".sv", "timestamp")) // the server fills in its own time
        Http.request("PUT", "$baseUrl/$LIST/$key.json?auth=${pass.token}", body.toString())
    }

    /** The database takes no changes to an entry without an owner either. */
    private fun JSONObject.belongsTo(pass: Account.Pass) = optString("uid") == pass.uid

    private fun saved(name: String): JSONObject? {
        val key = keyFor(name) ?: return null
        return JSONTokener(Http.request("GET", "$baseUrl/$LIST/$key.json")).nextValue() as? JSONObject
    }

    companion object {
        private const val LIST = "carnival"

        /** The database takes no higher score: see android/firebase/database.rules.json. */
        private const val HIGHEST = 2000

        /**
         * The database key for a player name, or null if nothing usable is left of it. An empty
         * key must never be used: it would point at the whole list and overwrite everybody.
         */
        fun keyFor(name: String): String? =
            clean(name).ifEmpty { null }?.let { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

        /**
         * The name as it goes on the board: capitals, digits and a few signs, with single spaces between
         * words. Nothing else, or somebody could look just like another player with letters that can't
         * be told apart. Accents come off, so that José becomes JOSE.
         */
        fun clean(name: String) = Normalizer.normalize(name.replace('\u2019', '\''), Normalizer.Form.NFD).uppercase()
            .replace(Regex("[^A-Z0-9 _!?'&+*-]"), "").replace(Regex(" +"), " ").trim().take(12).trim()

        /** Best score first. Skips anything that isn't a proper entry. */
        fun parse(json: String): List<Entry> {
            // Firebase sends a list instead of an object when the names are all small numbers.
            val items: List<Any?> = when (val root = JSONTokener(json).nextValue()) {
                is JSONObject -> root.keys().asSequence().map { root.opt(it) }.toList()
                is JSONArray -> List(root.length()) { root.opt(it) }
                else -> emptyList()
            }
            return items.filterIsInstance<JSONObject>()
                .filter { it.opt("score") is Number && it.optString("name").isNotBlank() }
                .map { Entry(it.getString("name"), it.getInt("score")) }
                .sortedByDescending { it.score }
        }
    }
}
