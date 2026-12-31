package im.fdx.v2ex.ui.topic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import im.fdx.v2ex.pref

private const val READ_COUNTS_KEY = "topic_read_counts"

internal val topicReadHistory by lazy {
    TopicReadHistory(pref.getString(READ_COUNTS_KEY, null)) { json ->
        pref.edit { putString(READ_COUNTS_KEY, json) }
    }
}

/** Reply totals at the last successful visit, in visit order. No post contents are stored. */
internal class TopicReadHistory(
    initial: String?,
    private val limit: Int = 500,
    private val save: (String) -> Unit
) {
    private val gson = Gson()
    private val type = object : TypeToken<LinkedHashMap<String, Int>>() {}.type
    private var counts by mutableStateOf(
        runCatching { gson.fromJson<LinkedHashMap<String, Int>>(initial, type) }
            .getOrNull() ?: linkedMapOf(),
        // Map equality ignores order, but revisiting a topic should move it to the end.
        policy = referentialEqualityPolicy()
    )

    /** Null distinguishes an unopened topic from a read topic with no new replies. */
    fun newReplies(account: String, topicId: String, total: Int): Int? {
        val seen = counts["$account:$topicId"] ?: return null
        return (total - seen).coerceAtLeast(0)
    }

    fun markRead(account: String, topicId: String, replies: Int) {
        if (topicId.isBlank()) return
        val key = "$account:$topicId"
        if (counts[key] == replies && counts.keys.lastOrNull() == key) return
        val recent = LinkedHashMap(counts)
        recent.remove(key)
        recent[key] = replies
        if (recent.size > limit) recent.remove(recent.keys.first())
        counts = recent
        save(gson.toJson(recent))
    }
}
