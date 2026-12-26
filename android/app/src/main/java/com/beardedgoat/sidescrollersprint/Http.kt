package com.beardedgoat.sidescrollersprint

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Plain web requests. They block, so call them off the main thread. */
object Http {
    /** The server answered, but not with what was asked for. */
    class Refused(val code: Int) : IOException("HTTP $code")

    /** Throws an [IOException] when the phone is offline or the server says no. */
    fun request(method: String, url: String, body: String? = null, type: String = "application/json; charset=utf-8"): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", type)
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            if (connection.responseCode !in 200..299) throw Refused(connection.responseCode)
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
