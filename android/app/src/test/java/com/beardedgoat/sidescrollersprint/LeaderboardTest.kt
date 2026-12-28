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
    private val address = "http://127.0.0.1:${server.port}"
    private var savedKey: String? = null
    private fun account() = Account({ savedKey }, { savedKey = it }, "$address/signUp", "$address/token")
    private val leaderboard = Leaderboard(account(), address)

    /** Signs everybody up as "me", and answers questions about scores with [entry]. */
    private fun online(entry: String) {
        answer = { method, uri ->
            when {
                "signUp" in uri -> 200 to """{"localId":"me","idToken":"pass","refreshToken":"key1","expiresIn":"3600"}"""
                "token" in uri -> 200 to """{"user_id":"me","id_token":"pass2","refresh_token":"key2","expires_in":"3600"}"""
                else -> 200 to if (method == "GET") entry else "{}"
            }
        }
    }
    private val writes get() = requests.filter { it.startsWith("PUT") }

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
        online("""{"name":"BILLY GOAT","score":10,"uid":"me"}""")
        leaderboard.submit("BILLY GOAT", 10)
        assertEquals(emptyList<String>(), writes)

        leaderboard.submit("BILLY GOAT", 11)
        assertTrue(writes.single().startsWith("PUT /carnival/BILLY%20GOAT.json?auth=pass "))
        val sent = JSONObject(writes.single().substringAfter("auth=pass "))
        assertEquals("BILLY GOAT", sent.getString("name"))
        assertEquals(11, sent.getInt("score"))
        assertEquals("me", sent.getString("uid"))
        assertEquals("""{".sv":"timestamp"}""", sent.getJSONObject("timestamp").toString())
        assertEquals(10, leaderboard.best("BILLY GOAT"))
    }

    @Test fun `leaves other people's names alone`() {
        online("""{"name":"GOAT","score":10,"uid":"somebody else"}""")
        assertThrows(Leaderboard.NameTaken::class.java) { leaderboard.submit("GOAT", 99) }
        assertEquals(emptyList<String>(), writes)
        assertNull("their score is not mine", leaderboard.best("GOAT"))
    }

    @Test fun `a name from before names had owners can be claimed`() {
        online("""{"name":"GOAT","score":10,"timestamp":1}""")
        assertEquals(10, leaderboard.best("GOAT"))
        leaderboard.submit("GOAT", 12)
        assertEquals(1, writes.size)
    }

    @Test fun `signs up once, and stays the same person`() {
        online("null")
        leaderboard.submit("GOAT", 1)
        leaderboard.submit("GOAT", 2)
        assertEquals(1, requests.count { "signUp" in it })
        assertEquals("key1", savedKey)
        Leaderboard(account(), address).submit("GOAT", 3) // the next time the app runs
        assertEquals(1, requests.count { "signUp" in it })
        assertTrue(requests.any { it.startsWith("POST /token") && "refresh_token=key1" in it })
        assertEquals("key2", savedKey)
        assertTrue("auth=pass2" in writes.last())
    }

    @Test fun `asks for a new pass when the old one runs out`() {
        online("null")
        val account = account()
        val start = 1_000_000L
        assertEquals("pass", account.pass(start).token)
        assertEquals("pass", account.pass(start + 50 * 60_000).token)
        assertEquals("pass2", account.pass(start + 56 * 60_000).token)
    }

    @Test fun `trouble with the sign-in is not mistaken for somebody else's name`() {
        for (code in listOf(400, 429, 503)) {
            answer = { _, uri -> if ("carnival" in uri) 200 to """{"name":"GOAT","score":5,"uid":"me"}""" else code to "{}" }
            assertThrows("$code", IOException::class.java) { Leaderboard(account(), address).submit("GOAT", 7) }
        }
        assertEquals(emptyList<String>(), writes)
    }

    @Test fun `never sends more than the database takes`() {
        online("null")
        leaderboard.submit("GOAT", 2345)
        assertTrue(writes.single().contains(""""score":2000"""))
    }

    private var savedScores: String? = null
    private fun unsent() = Unsent({ savedScores }, { savedScores = it })

    @Test fun `scores wait until the phone is online`() {
        answer = { _, _ -> 503 to "" }
        unsent().run {
            add("GOAT", 7)
            add("GOAT", 5)
            add("KID", 3)
            assertThrows(IOException::class.java) { send(leaderboard) }
        }
        assertTrue("GOAT" in unsent() && "KID" in unsent()) // the next time the app runs
        online("null")
        assertEquals(emptySet<String>(), unsent().send(leaderboard))
        assertEquals(2, writes.size)
        assertTrue(writes.single { "GOAT" in it }.contains(""""score":7"""))
        assertTrue("GOAT" !in unsent() && "KID" !in unsent())
        unsent().send(leaderboard)
        assertEquals("nothing is sent twice", 2, writes.size)
    }

    @Test fun `a score under somebody else's name is not kept`() {
        online("""{"name":"GOAT","score":5,"uid":"somebody else"}""")
        unsent().add("GOAT", 7)
        assertEquals(setOf("GOAT"), unsent().send(leaderboard))
        assertEquals(emptyList<String>(), writes)
        assertTrue("GOAT" !in unsent())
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
