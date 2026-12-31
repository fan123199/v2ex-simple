package im.fdx.v2ex.ui.topic

import org.junit.Assert.*
import org.junit.Test

class TopicReadHistoryTest {
    @Test
    fun countsOnlyRepliesAddedSinceTheLastVisit() {
        val history = TopicReadHistory(null) {}
        assertNull(history.newReplies("alice", "123", 10))
        history.markRead("alice", "123", 10)
        assertEquals(3, history.newReplies("alice", "123", 13))
        assertEquals(0, history.newReplies("alice", "123", 9))
        history.markRead("alice", "123", 13)
        assertEquals(0, history.newReplies("alice", "123", 13))
    }

    @Test
    fun restoresZeroReplyTopicsAndKeepsAccountsSeparate() {
        var saved: String? = null
        TopicReadHistory(null) { saved = it }.markRead("alice", "123", 0)
        val restored = TopicReadHistory(saved) {}
        assertEquals(2, restored.newReplies("alice", "123", 2))
        assertNull(restored.newReplies("bob", "123", 2))
        assertNull(restored.newReplies("", "123", 2))
    }

    @Test
    fun revisitingATopicKeepsItInTheBoundedHistory() {
        val history = TopicReadHistory(null, limit = 2) {}
        listOf("1", "2", "1", "3").forEach { history.markRead("alice", it, 0) }
        assertEquals(0, history.newReplies("alice", "1", 0))
        assertNull(history.newReplies("alice", "2", 0))
        assertEquals(0, history.newReplies("alice", "3", 0))
    }
}
