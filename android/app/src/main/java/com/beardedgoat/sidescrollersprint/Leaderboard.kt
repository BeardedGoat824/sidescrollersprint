package com.beardedgoat.sidescrollersprint

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The global high scores: the same Firebase database, and the same data layout, as the web
 * version (scores/NAME = {name, score, timestamp}). Uses Firebase's plain web address API, so
 * the app needs no Firebase library.
 *
 * Every function here blocks, so call them off the main thread. They throw [IOException] when
 * the phone is offline or the server says no.
 */
class Leaderboard(private val baseUrl: String = "https://game-dd2e6-default-rtdb.firebaseio.com") {

    data class Entry(val name: String, val score: Int)

    fun top(count: Int): List<Entry> {
        val body = try {
            request("GET", "$baseUrl/scores.json?orderBy=%22score%22&limitToLast=$count")
        } catch (e: HttpException) {
            // Firebase only sorts for us if the database has an index on "score". If it hasn't,
            // it answers 400, so get the scores unsorted instead.
            if (e.code != 400) throw e
            request("GET", "$baseUrl/scores.json")
        }
        return parse(body).take(count)
    }

    /** The best score saved online under [name], or null if there is none. */
    fun best(name: String): Int? {
        val key = keyFor(name) ?: return null
        return request("GET", "$baseUrl/scores/$key/score.json").trim().toDoubleOrNull()?.toInt()
    }

    /** Saves [score] under [name], unless a better or equal one is already there. */
    fun submit(name: String, score: Int, now: Long = System.currentTimeMillis()) {
        val key = keyFor(name) ?: return
        if (score <= (best(name) ?: 0)) return
        val body = JSONObject().put("name", name).put("score", score).put("timestamp", now)
        request("PUT", "$baseUrl/scores/$key.json", body.toString())
    }

    private class HttpException(val code: Int) : IOException("HTTP $code")

    private fun request(method: String, url: String, body: String? = null): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            if (connection.responseCode !in 200..299) throw HttpException(connection.responseCode)
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /**
         * The database key for a player name, or null if nothing usable is left of it. An empty
         * key must never be used: it would point at the whole list and overwrite everybody.
         */
        fun keyFor(name: String): String? {
            val cleaned = name.replace(Regex("""[.#$\[\]/\p{Cntrl}]"""), "").trim().take(50)
            if (cleaned.isEmpty()) return null
            return URLEncoder.encode(cleaned, "UTF-8").replace("+", "%20")
        }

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
