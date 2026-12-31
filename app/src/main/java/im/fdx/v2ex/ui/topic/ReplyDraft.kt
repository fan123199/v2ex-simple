package im.fdx.v2ex.ui.topic

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.Response

internal data class ReplyTarget(val username: String, val floor: Int)

internal class ReplyDraft {
    var text by mutableStateOf("")
    var target by mutableStateOf<ReplyTarget?>(null)
    var sending by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun beginSend(includeFloor: Boolean): String? {
        if (sending || text.isBlank()) return null
        sending = true
        failed = false
        val to = target ?: return text
        val floor = if (includeFloor && to.floor > 0) "#${to.floor} " else ""
        return "@${to.username} $floor$text"
    }

    fun finishSend(success: Boolean) = Snapshot.withMutableSnapshot {
        if (success) {
            text = ""
            target = null
        }
        failed = !success
        sending = false
    }
}

// Keep recent drafts across navigation, without writing private text to disk.
private val drafts by lazy { LruCache<String, ReplyDraft>(20) }

@Composable
internal fun rememberReplyDraft(account: String, topicId: String): ReplyDraft {
    val key = "$account:$topicId"
    val draft = remember(key) { drafts.get(key) ?: ReplyDraft() }
    DisposableEffect(key) {
        onDispose {
            if (draft.text.isNotEmpty()) drafts.put(key, draft)
            else drafts.remove(key)
        }
    }
    return draft
}

// The web form redirects back to the topic on success. A login redirect or a
// validation page returned with HTTP 200 must not discard the user's draft.
internal fun Response.confirmsReply(): Boolean {
    if (code != 302 && code != 303) return false
    val destination = request.url.resolve(header("Location") ?: return false) ?: return false
    return destination.host == request.url.host && destination.encodedPath == request.url.encodedPath
}
