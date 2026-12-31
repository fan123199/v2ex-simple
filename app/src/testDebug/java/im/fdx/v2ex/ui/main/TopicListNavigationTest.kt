package im.fdx.v2ex.ui.main

import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class TopicListNavigationTest {
    @Test
    fun navigatingBackReusesTheTabButManualRefreshAndAccountChangesReloadIt() {
        val calls = mutableListOf<Pair<Call, Callback>>()
        val client = OkHttpClient()
        val viewModel = TopicListViewModel { url, _, callback ->
            calls += client.newCall(Request.Builder().url(url).build()) to callback
        }
        fun enter(account: String) = viewModel.init("heated", null, null, null, account)
        fun respond() {
            val (call, callback) = calls.last()
            callback.onResponse(call, Response.Builder()
                .request(call.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""[{"id":123,"title":"Topic","created":1}]""".toResponseBody())
                .build())
        }

        enter("A")
        enter("A")
        assertEquals(1, calls.size)
        respond()
        val list = viewModel.uiState.value.topics
        enter("A")
        assertEquals(1, calls.size)
        assertSame(list, viewModel.uiState.value.topics)
        viewModel.refresh()
        assertEquals(2, calls.size)
        respond()
        enter("B")
        assertEquals(3, calls.size)
    }
}
