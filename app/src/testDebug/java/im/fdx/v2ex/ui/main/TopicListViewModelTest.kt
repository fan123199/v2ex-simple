package im.fdx.v2ex.ui.main

import im.fdx.v2ex.data.network.NetManager.API_HEATED
import java.io.IOException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.*
import org.junit.Test

class TopicListViewModelTest {
    @Test
    fun stringResponseDoesNotEscapeCallback() {
        val (viewModel, calls) = startHeated()
        val body = TrackingBody("\"Too many requests\"")

        calls.last().respond(body)

        assertFailed(viewModel)
        assertTrue(body.closed)
    }

    @Test
    fun invalidResponsesLeaveLoadingStateAndCloseBody() {
        for (payload in listOf(
            "<html>Access denied</html>",
            "{\"message\":\"rate limited\"}",
            "[{",
            "",
            "null",
            "[null]"
        )) {
            val (viewModel, calls) = startHeated()
            val body = TrackingBody(payload)

            calls.last().respond(body)

            assertFailed(viewModel)
            assertTrue("Response body was not closed for $payload", body.closed)
        }
    }

    @Test
    fun unsuccessfulHttpResponseIsRejectedBeforeParsing() {
        for (code in listOf(302, 403, 429, 500)) {
            val (viewModel, calls) = startHeated()
            val body = TrackingBody(VALID_TOPICS)

            calls.last().respond(body, code)

            assertFailed(viewModel)
            assertEquals("HTTP Error: $code", viewModel.uiState.value.error)
            assertTrue(viewModel.uiState.value.topics.isEmpty())
            assertTrue(body.closed)
        }
    }

    @Test
    fun failurePreservesTopicsAndRefreshRecovers() {
        val (viewModel, calls) = startHeated()
        calls.last().respond(TrackingBody(VALID_TOPICS))
        assertEquals("123", viewModel.uiState.value.topics.single().id)

        viewModel.refresh()
        calls.last().respond(TrackingBody("\"rate limited\""))
        assertFailed(viewModel)
        assertEquals("123", viewModel.uiState.value.topics.single().id)

        viewModel.refresh()
        assertNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.isLoading)
        calls.last().respond(TrackingBody(VALID_TOPICS.replace("123", "456")))

        assertEquals("456", viewModel.uiState.value.topics.single().id)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun readFailureIsHandledAndResponseIsClosed() {
        val (viewModel, calls) = startHeated()
        val body = TrackingBody(VALID_TOPICS, failRead = true)

        calls.last().respond(body)

        assertFailed(viewModel)
        assertTrue(body.closed)
    }

    @Test
    fun networkFailureCanBeRetried() {
        val (viewModel, calls) = startHeated()
        calls.last().fail(IOException("Connection reset"))
        assertFailed(viewModel)

        viewModel.refresh()
        calls.last().respond(TrackingBody(VALID_TOPICS))

        assertEquals(1, viewModel.uiState.value.topics.size)
        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun successfulHotListDoesNotRequestAnotherPage() {
        val (viewModel, calls) = startHeated()
        val body = TrackingBody(VALID_TOPICS)
        calls.last().respond(body)

        assertEquals("123", viewModel.uiState.value.topics.single().id)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.isEnd)
        assertTrue(body.closed)

        viewModel.loadMore()

        assertEquals(1, calls.size)
    }

    @Test
    fun emptyArrayIsAValidFinishedList() {
        val (viewModel, calls) = startHeated()
        calls.last().respond(TrackingBody("[]"))

        assertTrue(viewModel.uiState.value.topics.isEmpty())
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.isEnd)
    }

    private fun startHeated(): Pair<TopicListViewModel, MutableList<FakeCall>> {
        val calls = mutableListOf<FakeCall>()
        val viewModel = TopicListViewModel { url, _, callback ->
            assertEquals(API_HEATED, url)
            FakeCall().also {
                calls.add(it)
                it.enqueue(callback)
            }
        }
        viewModel.init(tab = "heated", type = null, username = null, nodeName = null)
        assertTrue(viewModel.uiState.value.isLoading)
        return viewModel to calls
    }

    private fun assertFailed(viewModel: TopicListViewModel) {
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.error.isNullOrBlank())
    }

    private class FakeCall : Call by OkHttpClient().newCall(
        Request.Builder().url(API_HEATED).build()
    ) {
        private lateinit var callback: Callback

        override fun enqueue(responseCallback: Callback) {
            callback = responseCallback
        }

        fun respond(body: ResponseBody, code: Int = 200) {
            callback.onResponse(this, Response.Builder()
                .request(request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("Test response")
                .body(body)
                .build())
        }

        fun fail(error: IOException) = callback.onFailure(this, error)

    }

    private class TrackingBody(payload: String, failRead: Boolean = false) : ResponseBody() {
        var closed = false
            private set
        private val responseSource = object : ForwardingSource(Buffer().writeUtf8(payload)) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (failRead) throw IOException("Connection reset while reading response")
                return super.read(sink, byteCount)
            }

            override fun close() {
                closed = true
                super.close()
            }
        }.buffer()

        override fun contentType() = "application/json".toMediaType()
        override fun contentLength(): Long = -1
        override fun source(): BufferedSource = responseSource
    }

    companion object {
        private const val VALID_TOPICS = """[{"id":123,"title":"Hot topic","created":1}]"""
    }
}
