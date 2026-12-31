package im.fdx.v2ex.ui.topic

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.*
import org.junit.Test

class ReplyDraftTest {
    @Test
    fun changingAndRemovingRecipientPreservesBody() {
        val draft = ReplyDraft()
        draft.target = ReplyTarget("first", 2)
        draft.text = "第一行\n第二行"
        draft.target = ReplyTarget("second", 3)
        assertEquals("@second #3 第一行\n第二行", draft.beginSend(includeFloor = true))
        draft.finishSend(false)
        draft.target = null
        assertEquals("第一行\n第二行", draft.beginSend(includeFloor = false))
    }

    @Test
    fun cannotSubmitEmptyBodyOrDoubleSubmit() {
        val draft = ReplyDraft()
        draft.target = ReplyTarget("someone", 2)
        draft.text = "  "
        assertNull(draft.beginSend(true))
        assertFalse(draft.sending)
        draft.text = "hello"
        assertEquals("@someone hello", draft.beginSend(false))
        assertTrue(draft.sending)
        assertNull(draft.beginSend(false))
    }

    @Test
    fun onlySuccessfulSubmissionClearsTheDraftAndRecipient() {
        val draft = ReplyDraft()
        draft.target = ReplyTarget("user", 4)
        draft.text = "hello"
        draft.beginSend(true)
        draft.finishSend(false)
        assertTrue(draft.failed)
        assertFalse(draft.sending)
        assertEquals("hello", draft.text)
        assertEquals(ReplyTarget("user", 4), draft.target)
        assertEquals("@user #4 hello", draft.beginSend(true))
        draft.finishSend(true)
        assertFalse(draft.failed)
        assertFalse(draft.sending)
        assertNull(draft.target)
        assertEquals("", draft.text)
    }

    @Test
    fun onlyRedirectsBackToTheSameTopicConfirmTheWebForm() {
        fun confirmed(status: Int, location: String? = null): Boolean = Response.Builder()
            .request(Request.Builder().url("https://www.v2ex.com/t/123").build())
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message("test")
            .apply { if (location != null) header("Location", location) }
            .build()
            .use { it.confirmsReply() }

        assertTrue(confirmed(302, "/t/123?p=2#reply105"))
        assertTrue(confirmed(303, "https://www.v2ex.com/t/123"))
        assertFalse(confirmed(302, "/signin"))
        assertFalse(confirmed(302, "/t/1234"))
        assertFalse(confirmed(302, "https://example.org/t/123"))
        assertFalse(confirmed(302))
        assertFalse(confirmed(200))
        assertFalse(confirmed(500))
    }
}
