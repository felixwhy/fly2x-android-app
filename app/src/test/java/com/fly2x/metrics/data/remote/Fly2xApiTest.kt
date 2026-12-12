package com.fly2x.metrics.data.remote

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class Fly2xApiTest {

    private lateinit var server: HttpServer
    private val requests = ConcurrentLinkedQueue<RecordedRequest>()
    private val date = "2026-11-10"

    @Volatile
    private var responseForPage: (Int) -> String = { """{"data":[]}""" }

    private val baseUrl: String get() = "http://127.0.0.1:${server.address.port}"

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v1/life-entries") { exchange ->
            val query = exchange.requestURI.query.split('&').associate {
                it.substringBefore('=') to it.substringAfter('=')
            }
            requests.add(RecordedRequest(query, exchange.requestHeaders.getFirst("Authorization"), exchange.requestMethod))
            val body = responseForPage(query["page"]?.toInt() ?: 1).toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @After
    fun stopServer() {
        server.stop(0)
    }

    @Test
    fun readsAllPagesForTheSelectedDay() = runBlocking {
        responseForPage = { page ->
            if (page == 1) {
                """{"data":[{"date":"$date","metric":"screen_time_total","value":385},{"date":"$date","metric":"steps","value":"9820"}],"meta":{"last_page":2}}"""
            } else {
                """{"data":[{"date":"$date","metric":"screen_zhihu"}],"meta":{"last_page":2}}"""
            }
        }

        val entries = Fly2xApi().fetchEntries(baseUrl, "test-token", date, date)

        assertEquals(3, entries.size)
        assertEquals(2, entries.countScreenTimeEntries(date))
        assertEquals(385.0, entries.valueFor(date, "screen_time_total")!!, 0.0)
        assertEquals(9820.0, entries.valueFor(date, "steps")!!, 0.0)
        assertEquals(null, entries.valueFor(date, "screen_zhihu"))
        assertEquals(listOf("1", "2"), requests.map { it.query["page"] })
        assertTrue(requests.all { it.query["from"] == date && it.query["to"] == date })
        assertTrue(requests.all { it.authorization == "Bearer test-token" && it.method == "GET" })
    }

    @Test
    fun supportsNestedPaginationMetadata() = runBlocking {
        responseForPage = { page ->
            """{"data":[{"date":"$date","metric":"screen_app_$page"}],"meta":{"pagination":{"last_page":2}}}"""
        }

        val entries = Fly2xApi().fetchEntries(baseUrl, "test-token", date, date)

        assertEquals(2, entries.countScreenTimeEntries(date))
        assertEquals(2, requests.size)
    }

    @Test
    fun handlesAnEmptyUnpagedResponse() = runBlocking {
        val entries = Fly2xApi().fetchEntries(baseUrl, "test-token", date, date)

        assertTrue(entries.isEmpty())
        assertEquals(1, requests.size)
    }

    @Test
    fun rejectsInvalidResponsesInsteadOfReportingZeroEntries() {
        responseForPage = { """{"message":"unexpected response"}""" }

        val error = assertThrows(ApiException::class.java) {
            runBlocking { Fly2xApi().fetchEntries(baseUrl, "test-token", date, date) }
        }

        assertEquals("invalid_response", error.code)
    }

    private data class RecordedRequest(
        val query: Map<String, String>,
        val authorization: String?,
        val method: String,
    )
}
