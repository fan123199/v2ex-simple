package im.fdx.v2ex.ui.topic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import im.fdx.v2ex.R
import im.fdx.v2ex.data.model.Reply
import im.fdx.v2ex.ui.common.HtmlText

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReplyItem(
    reply: Reply,
    onMemberClick: (String?) -> Unit,
    onReplyClick: (Reply) -> Unit,
    onThankClick: (Reply) -> Unit,
    onLongClick: (Reply) -> Unit,
    onMentionClick: (String, Int?) -> Unit,
    onImageClick: (List<String>, Int) -> Unit = { _, _ -> },
    enabled: Boolean = true,
    highlighted: Boolean = false
) {
    val background by animateColorAsState(
        if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
        animationSpec = tween(260),
        label = "Reference highlight"
    )
    val interactionModifier = if (enabled) {
        Modifier.combinedClickable(
            onClick = { onReplyClick(reply) },
            onLongClick = { onLongClick(reply) }
        )
    } else Modifier

    val avatarModifier = if (enabled) {
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = { onMemberClick(reply.member?.username) },
                onLongClick = { onLongClick(reply) }
            )
    } else {
        Modifier
            .size(32.dp)
            .clip(CircleShape)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .then(interactionModifier)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                AsyncImage(
                    model = reply.member?.avatarNormalUrl,
                    contentDescription = stringResource(R.string.it_is_avatar),
                    contentScale = ContentScale.Crop,
                    modifier = avatarModifier
                )

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = reply.member?.username ?: "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (reply.isLouzu) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "OP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .border(
                                            width = 0.5.dp,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(2.dp)
                                        )
                                        .padding(horizontal = 4.dp, vertical = 0.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = reply.createdOriginal,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "#${reply.getRowNum()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    HtmlText(
                        html = reply.content_rendered,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth(),
                        onImageClick = onImageClick,
                        onLongClick = if (enabled) ({ onLongClick(reply) }) else null,
                        onMentionClick = onMentionClick
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (enabled) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = stringResource(R.string.reply),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable(role = Role.Button) { onReplyClick(reply) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .size(16.dp)
                            )
                        }
                        Row(
                            modifier = (if (enabled) Modifier.clickable { onThankClick(reply) } else Modifier)
                                .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (reply.isThanked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = stringResource(R.string.thanks),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            if (reply.thanks > 0) {
                                Text(
                                    text = reply.thanks.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (reply.isThanked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 2.dp)
                                )
                            }
                        }
                    }

                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
        }
    }
}
