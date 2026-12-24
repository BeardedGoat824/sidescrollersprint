package com.beardedgoat.sidescrollersprint

import com.beardedgoat.sidescrollersprint.Leaderboard.Entry
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LeaderboardTest {
    private val requests = mutableListOf<String>()
    private var answer: (method: String, uri: String) -> Pair<Int, String> = { _, _ -> 200 to "null" }
    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += "${request.method} ${request.path} ${request.body.readUtf8()}".trim()
                val (code, body) = answer(request.method!!, request.path!!)
                return MockResponse().setResponseCode(code).setBody(body)
            }
        }
        start()
    }
    private val leaderboard = Leaderboard("http://127.0.0.1:${server.port}")

    @After fun stop() = server.shutdown()

    @Test fun `sorts best first and skips broken entries`() {
        val json = """{"A":{"name":"A","score":3},"B":{"name":"B","score":12,"timestamp":1},"C":{"score":99},"D":7,"E":{"name":"E","score":"x"}}"""
        assertEquals(listOf(Entry("B", 12), Entry("A", 3)), Leaderboard.parse(json))
    }

    @Test fun `understands empty and list shaped answers`() {
        assertEquals(emptyList<Entry>(), Leaderboard.parse("null"))
        assertEquals(listOf(Entry("1", 5)), Leaderboard.parse("""[null,{"name":"1","score":5}]"""))
    }

    @Test fun `asks for unsorted scores when the database has no index`() {
        answer = { _, uri ->
            if ("orderBy" in uri) 400 to """{"error":"Index not defined"}"""
            else 200 to (1..9).joinToString(",", "{", "}") { """"P$it":{"name":"P$it","score":$it}""" }
        }
        assertEquals(listOf("P9", "P8", "P7", "P6", "P5"), leaderboard.top(5).map { it.name })
    }

    @Test fun `saves only better scores`() {
        answer = { method, _ -> 200 to if (method == "GET") "10" else "{}" }
        leaderboard.submit("BILLY GOAT", 10)
        assertEquals(listOf("GET /scores/BILLY%20GOAT/score.json"), requests)

        requests.clear()
        leaderboard.submit("BILLY GOAT", 11, now = 42)
        assertTrue(requests[1].startsWith("PUT /scores/BILLY%20GOAT.json "))
        val sent = JSONObject(requests[1].substringAfter(".json "))
        assertEquals("BILLY GOAT", sent.getString("name"))
        assertEquals(11, sent.getInt("score"))
        assertEquals(42, sent.getLong("timestamp"))
    }

    @Test fun `never writes to the whole list`() {
        assertNull(Leaderboard.keyFor("$#./[]"))
        assertNull(Leaderboard.keyFor("  "))
        leaderboard.submit("$#./[]", 100)
        assertEquals(emptyList<String>(), requests)
        assertEquals("AB%3F", Leaderboard.keyFor("A/B?"))
    }

    @Test fun `a refusal is reported as a connection problem`() {
        answer = { _, _ -> 401 to """{"error":"Permission denied"}""" }
        assertThrows(IOException::class.java) { leaderboard.top(5) }
    }
}
