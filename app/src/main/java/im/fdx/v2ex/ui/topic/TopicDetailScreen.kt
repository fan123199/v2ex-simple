package im.fdx.v2ex.ui.topic

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import im.fdx.v2ex.data.model.Reply
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.viewmodel.compose.viewModel
import im.fdx.v2ex.data.model.Topic
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import im.fdx.v2ex.R
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import im.fdx.v2ex.data.network.NetManager
import im.fdx.v2ex.data.network.removeVia
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import im.fdx.v2ex.ui.common.HtmlText
import im.fdx.v2ex.utils.UserStore
import im.fdx.v2ex.pref
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalSoftwareKeyboardController



@Composable
fun TopicDetailScreen(
    topicId: String,
    initialTopic: Topic?,
    onBackClick: () -> Unit,
    onMemberClick: (String?) -> Unit,
    onReportClick: (String, String) -> Unit,
    onLoginClick: () -> Unit,
    onImageClick: (List<String>, Int) -> Unit
) {
    val enableSwipe = im.fdx.v2ex.pref.getBoolean("pref_viewpager", false)
    val topicList = TopicListStore.currentTopics
    val initialIndex = topicList.indexOfFirst { it.id == topicId }

    if (enableSwipe && initialIndex != -1) {
        val pagerState = rememberPagerState(initialPage = initialIndex) { topicList.size }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val topic = topicList[page]
            TopicDetailContent(
                topicId = topic.id,
                isCurrent = pagerState.settledPage == page,
                initialTopic = topic,
                onBackClick = onBackClick,
                onMemberClick = onMemberClick,
                onReportClick = onReportClick,
                onLoginClick = onLoginClick,
                onImageClick = onImageClick
            )
        }
    } else {
        TopicDetailContent(
            topicId = topicId,
            initialTopic = initialTopic,
            onBackClick = onBackClick,
            onMemberClick = onMemberClick,
            onReportClick = onReportClick,
            onLoginClick = onLoginClick,
            onImageClick = onImageClick
        )
    }
}

private data class ReplyReturnPoint(
    val sourceId: String,
    val floor: Int,
    val topReplyId: String?,
    val offset: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicDetailContent(
    topicId: String,
    isCurrent: Boolean = true,
    initialTopic: Topic?,
    onBackClick: () -> Unit,
    onMemberClick: (String?) -> Unit,
    onReportClick: (String, String) -> Unit,
    onLoginClick: () -> Unit,
    onImageClick: (List<String>, Int) -> Unit
) {
    val user by UserStore.user.collectAsState()
    val account = user?.username.orEmpty()
    val viewModel: TopicDetailViewModel = viewModel(key = "topic_${account}_$topicId")
    val draft = rememberReplyDraft(account, topicId)
    var selectedReply by remember { mutableStateOf<Reply?>(null) }
    var showReplySheet by remember { mutableStateOf(false) }
    var showUserRepliesSheet by remember { mutableStateOf(false) }
    var quotedReply by remember { mutableStateOf<Reply?>(null) }
    var showQuoteSheet by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var quoteSource by remember { mutableStateOf<Reply?>(null) }
    var returnPoint by remember { mutableStateOf<ReplyReturnPoint?>(null) }
    var highlightedId by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState()
    val reportSheetState = rememberModalBottomSheetState()
    val clipboardManager = LocalClipboard.current
    LaunchedEffect(viewModel) {
        viewModel.init(topicId, initialTopic)
    }

    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val startReply: (Reply) -> Unit = { reply ->
        val name = reply.member?.username
        if (!draft.sending && !name.isNullOrBlank()) {
            draft.target = ReplyTarget(name, reply.getRowNum())
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    // A neighboring page can be composed before it is actually opened.
    val loadedTopic = uiState.topic
    LaunchedEffect(isCurrent, account, topicId, uiState.hasLoaded, loadedTopic?.replies) {
        if (isCurrent && uiState.hasLoaded && !loadedTopic?.title.isNullOrBlank()) {
            topicReadHistory.markRead(account, topicId, loadedTopic.replies ?: 0)
        }
    }
    LaunchedEffect(highlightedId) {
        if (highlightedId != null) {
            delay(1800)
            highlightedId = null
        }
    }

    val loginActionStr = stringResource(R.string.login)
    val missingReplyMessage = stringResource(R.string.referenced_reply_unavailable)
    val openMention: (Reply, String, Int?) -> Unit = { source, username, floor ->
        val found = viewModel.findMentionedReply(source.id, username, floor)
        if (found != null) {
            // Following another @ in the preview must keep the original reading position.
            if (!showQuoteSheet) quoteSource = source
            quotedReply = found
            showQuoteSheet = true
        } else {
            scope.launch { snackbarHostState.showSnackbar(missingReplyMessage) }
        }
    }

    
    val toastPostReplySuccess = stringResource(R.string.toast_post_reply_success)
    val toastFavorSuccess = stringResource(R.string.toast_favor_success)
    val toastUnfavorSuccess = stringResource(R.string.toast_unfavor_success)
    val toastThankTopicSuccess = stringResource(R.string.toast_thank_topic_success)
    val toastIgnoreTopicSuccess = stringResource(R.string.toast_ignore_topic_success)
    val toastIgnoreReplySuccess = stringResource(R.string.toast_ignore_reply_success)
    val toastThankReplySuccess = stringResource(R.string.toast_thank_reply_success)
    
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                TopicDetailEvent.PostReplySuccess -> toastPostReplySuccess
                TopicDetailEvent.FavorTopicSuccess -> toastFavorSuccess
                TopicDetailEvent.UnfavorTopicSuccess -> toastUnfavorSuccess
                TopicDetailEvent.ThankTopicSuccess -> toastThankTopicSuccess
                TopicDetailEvent.IgnoreTopicSuccess -> toastIgnoreTopicSuccess
                TopicDetailEvent.IgnoreReplySuccess -> toastIgnoreReplySuccess
                TopicDetailEvent.ThankReplySuccess -> toastThankReplySuccess
                is TopicDetailEvent.RequestReportTopic -> null
                is TopicDetailEvent.RequestReportReply -> null
                is TopicDetailEvent.ShowErrorMessage -> event.error
            }
            if (event == TopicDetailEvent.PostReplySuccess) {
                focusManager.clearFocus()
            }
            if (message != null) {
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    var showMoreActions by remember { mutableStateOf(false) }

    val topicUrl = "${NetManager.HTTPS_V2EX_BASE}/t/$topicId"

    val showTitleInBar by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || (listState.firstVisibleItemScrollOffset > 100)
        }
    }

    // Infinite Scroll
    LaunchedEffect(listState, viewModel) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .filter { index ->
                index != null && index >= uiState.replies.size - 2 && !uiState.isLoading && !uiState.isEnd && uiState.replies.isNotEmpty()
            }
            .collect {
                viewModel.loadMore()
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (showTitleInBar) {
                        Text(
                            text = uiState.topic?.title ?: "",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    returnPoint?.let { point ->
                        FilledTonalButton(
                            onClick = {
                                val sourceIndex = uiState.replies.indexOfFirst { it.id == point.sourceId }
                                val topIndex = uiState.replies.indexOfFirst { it.id == point.topReplyId }
                                returnPoint = null
                                if (sourceIndex >= 0) {
                                    scope.launch {
                                        if (point.topReplyId == null || topIndex >= 0) {
                                            listState.scrollToItem(topIndex + 1, point.offset)
                                        } else {
                                            listState.scrollToItem(sourceIndex + 1)
                                        }
                                        highlightedId = point.sourceId
                                    }
                                } else {
                                    scope.launch { snackbarHostState.showSnackbar(missingReplyMessage) }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.return_to_reply, point.floor))
                        }
                    }
                    IconButton(onClick = { showMoreActions = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.more),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    DropdownMenu(
                        expanded = showMoreActions,
                        onDismissRequest = { showMoreActions = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (uiState.isFavored) stringResource(R.string.unFavor) else stringResource(R.string.favor)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (uiState.isFavored) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = null,
                                    tint = if (uiState.isFavored) Color(0xFFFFB300) else MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                if (im.fdx.v2ex.utils.verifyLogin(
                                        context,
                                        snackbarHostState,
                                        scope,
                                        loginActionStr,
                                        onLoginClick = onLoginClick
                                    )
                                ) {
                                    viewModel.favorTopic()
                                }
                                showMoreActions = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.thanks)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (uiState.isThanked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (uiState.isThanked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                if (!uiState.isThanked) {
                                    if (im.fdx.v2ex.utils.verifyLogin(
                                            context,
                                            snackbarHostState,
                                            scope,
                                            actionLabel = loginActionStr,
                                            onLoginClick = onLoginClick
                                        )
                                    ) {
                                        viewModel.thankTopic()
                                    }
                                }
                                showMoreActions = false
                            },
                            enabled = !uiState.isThanked
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ignore)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Block,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                if (im.fdx.v2ex.utils.verifyLogin(
                                        context,
                                        snackbarHostState,
                                        scope,
                                        loginActionStr,
                                        onLoginClick = onLoginClick
                                    )
                                ) {
                                    viewModel.ignoreTopic()
                                }
                                showMoreActions = false
                            }
                        )

                        val shareToStr = stringResource(R.string.share_to)
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_share)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, topicUrl)
                                }
                                context.startActivity(
                                    Intent.createChooser(
                                        shareIntent,
                                        shareToStr
                                    )
                                )
                                showMoreActions = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_open_in_browser)) },
                            leadingIcon = {
                                Icon(
                                    painterResource(id = R.drawable.ic_website),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(topicUrl)))
                                showMoreActions = false
                            }
                        )
                        val str3 = stringResource(R.string.not_login_tips)
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.report_abuse)) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                showMoreActions = false
                                if (!im.fdx.v2ex.myApp.isLogin) {
                                    android.widget.Toast.makeText(
                                        context,
                                        str3,
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    showReportSheet = true
                                }
                            }
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            BottomReplyInput(
                draft = draft,
                focusRequester = focusRequester,
                onSend = {
                    if (im.fdx.v2ex.utils.verifyLogin(
                            context, snackbarHostState, scope, loginActionStr, onLoginClick
                        )
                    ) {
                        viewModel.postReply(draft, pref.getBoolean("pref_add_row", false))
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding()
                )
            ) {
                PullToRefreshBox(
                    isRefreshing = false,
                    onRefresh = { viewModel.refresh() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Header (Topic Content) - styled like TopicItem
                        item {
                            uiState.topic?.let { topic ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                                ) {
                                    // Title row with reply count (unlimited lines)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = topic.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )

                                        if ((topic.replies ?: 0) > 0) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(start = 4.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_message_black_24dp),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(2.dp))
                                                Text(
                                                    text = topic.replies.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Author info row (avatar, username, time, node)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Avatar
                                        AsyncImage(
                                            model = topic.member?.avatarNormalUrl,
                                            contentDescription = stringResource(R.string.it_is_avatar),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .clickable { onMemberClick(topic.member?.username ?: "") }
                                        )

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Text(
                                            text = topic.member?.username ?: "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.clickable {
                                                onMemberClick(
                                                    topic.member?.username ?: ""
                                                )
                                            }
                                        )

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Text(
                                            text = topic.showCreated(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        Spacer(modifier = Modifier.weight(1f))

                                        if (!topic.node?.title.isNullOrEmpty()) {
                                            Text(
                                                text = topic.node?.title ?: "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceVariant,
                                                        RoundedCornerShape(4.dp)
                                                    )
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    // Topic Content
                                    SelectionContainer {
                                        Column {
                                            HtmlText(
                                                html = topic.content_rendered ?: "",
                                                style = MaterialTheme.typography.bodyLarge,
                                                onImageClick = onImageClick
                                            )

                                            // Appendices (附言)
                                            topic.comments.forEachIndexed { index, comment ->
                                                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    Text(
                                                        text = "第 ${index + 1} 条附言  ·  ${comment.createdOriginal.removeVia()}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                        modifier = Modifier.padding(bottom = 8.dp)
                                                    )
                                                    HtmlText(
                                                        html = comment.content,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        onImageClick = onImageClick
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                                }
                            }
                        }

                        // Replies
                        items(uiState.replies, key = { it.id }) { reply ->
                            ReplyItem(
                                reply = reply,
                                onMemberClick = { onMemberClick(it ?: "") },
                                onReplyClick = startReply,
                                highlighted = highlightedId == reply.id,
                                onThankClick = {
                                    if (im.fdx.v2ex.utils.verifyLogin(
                                            context,
                                            snackbarHostState,
                                            scope,
                                            actionLabel = loginActionStr,
                                            onLoginClick = onLoginClick
                                        )
                                    ) {
                                        if (!it.isThanked) {
                                            viewModel.thankReply(it.id)
                                        }
                                    }
                                },
                                onLongClick = {
                                    selectedReply = it
                                    showReplySheet = true
                                },
                                onMentionClick = { username, floor ->
                                    openMention(reply, username, floor)
                                },
                                onImageClick = onImageClick
                            )
                        }

                        if (uiState.isLoading && uiState.page > 1) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.isLoading && uiState.page == 1) {
                LinearProgressIndicator(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = innerPadding.calculateTopPadding())
                            .align(Alignment.TopCenter)
                )
            }

        }

        if (showReplySheet) {
            ModalBottomSheet(
                onDismissRequest = { showReplySheet = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                ) {
                    val scope = rememberCoroutineScope()
                    val currentReply = uiState.replies.find { it.id == selectedReply?.id } ?: selectedReply
                    val reportReplyTitle = currentReply?.let { stringResource(R.string.report_reply_title, it.content.take(20) ) } ?: ""
                    val reportReplyContent = currentReply?.let { stringResource(R.string.report_reply_content, it.id, it.member?.username ?: "", topicUrl) } ?: ""
                    
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.reply)) },
                        leadingContent = {
                            Icon(
                                Icons.AutoMirrored.Filled.Reply,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier.clickable {
                            currentReply?.let(startReply)
                            showReplySheet = false
                        }
                    )
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.copy_content)) },
                        leadingContent = {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier.clickable {
                            selectedReply?.let {
                                scope.launch {
                                    clipboardManager.setClipEntry(
                                        ClipEntry(
                                            ClipData.newPlainText(
                                                "reply",
                                                AnnotatedString(it.content)
                                            )
                                        )
                                    )
                                }
                            }
                            showReplySheet = false
                        }
                    )
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.thanks)) },
                        leadingContent = {
                            Icon(
                                imageVector = if (currentReply?.isThanked == true) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                tint = if (currentReply?.isThanked == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier.clickable(enabled = currentReply?.isThanked == false) {
                            if (im.fdx.v2ex.utils.verifyLogin(
                                    context,
                                    snackbarHostState,
                                    scope,
                                    actionLabel = loginActionStr,
                                    onLoginClick = onLoginClick
                                )
                            ) {
                                currentReply?.let { it ->
                                    viewModel.thankReply(it.id)
                                }
                            }
                            showReplySheet = false
                        }
                    )
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.hide_reply)) },
                        leadingContent = {
                            Icon(
                                Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                if (im.fdx.v2ex.utils.verifyLogin(
                                        context,
                                        snackbarHostState,
                                        scope,
                                        actionLabel = loginActionStr,
                                        onLoginClick = onLoginClick
                                    )
                                ) {
                                    selectedReply?.let { viewModel.ignoreReply(it.id) }
                                }
                                showReplySheet = false
                            }
                        )
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.show_user_all_reply)) },
                            leadingContent = {
                                Icon(
                                    Icons.Default.PersonSearch,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                currentReply?.let {
                                    viewModel.filterByUser(it.member?.username ?: "")
                                    showUserRepliesSheet = true
                                }
                                showReplySheet = false
                            }
                        )
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.show_conversation)) },
                            leadingContent = {
                                Icon(
                                    Icons.Default.Forum,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                currentReply?.let {
                                    viewModel.showConversation(it.id)
                                    showUserRepliesSheet = true
                                }
                                showReplySheet = false
                            }
                        )
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.report_abuse)) },
                            leadingContent = {
                                Icon(
                                    Icons.Default.Report,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                showReplySheet = false
                                onReportClick(reportReplyTitle, reportReplyContent)
                            }
                        )
                    }
                }
            }

            if (showReportSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showReportSheet = false },
                    sheetState = reportSheetState,
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    Column(modifier = Modifier.padding(bottom = 32.dp)) {
                        Text(
                            text = stringResource(R.string.report_reason_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                        val reasons = stringArrayResource(R.array.report_reasons)
                        reasons.forEach { reason ->
                            val reportTitle = stringResource(R.string.report_topic_title, uiState.topic?.title ?: "")
                            val reportContent = stringResource(R.string.report_topic_content, topicUrl, uiState.topic?.member?.username ?: "", reason)
                            ListItem(
                                headlineContent = { Text(reason) },
                                modifier = Modifier.clickable {
                                    showReportSheet = false
                                     onReportClick(reportTitle, reportContent)
                                 }
                             )
                         }
                     }
                 }
             }

             if (showUserRepliesSheet) {
                 ModalBottomSheet(
                     onDismissRequest = { 
                         showUserRepliesSheet = false
                         viewModel.clearFilter()
                     },
                     sheetState = rememberModalBottomSheetState(),
                     containerColor = MaterialTheme.colorScheme.surface,
                     tonalElevation = 0.dp
                 ) {
                     Column(
                         modifier = Modifier
                             .fillMaxWidth()
                             .padding(bottom = 32.dp)
                     ) {
                          if (uiState.filterType == FilterType.User) {
                              Text(
                                  text = stringResource(R.string.all_replies_of_user, uiState.filterTarget ?: ""),
                                  style = MaterialTheme.typography.titleMedium,
                                  modifier = Modifier.padding(16.dp)
                              )
                          }
                         
                         LazyColumn(
                             modifier = Modifier
                                 .fillMaxWidth()
                                 .weight(1f, fill = false)
                         ) {
                             items(uiState.filteredReplies, key = { it.id }) { reply ->
                                  ReplyItem(
                                      reply = reply,
                                      onMemberClick = { },
                                      onReplyClick = { },
                                      onThankClick = { },
                                      onLongClick = { },
                                      onMentionClick = { username, floor -> openMention(reply, username, floor) },
                                      enabled = false
                                  )
                                 HorizontalDivider()
                             }
                         }
                     }
                 }
             }

            // Show the referenced comment without leaving the current topic.
            if (showQuoteSheet) {
                quotedReply?.let { reference ->
                    ModalBottomSheet(
                        onDismissRequest = { showQuoteSheet = false },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                            item {
                                ReplyItem(
                                    reply = reference,
                                    onMemberClick = {},
                                    onReplyClick = {},
                                    onThankClick = {},
                                    onLongClick = {},
                                    onMentionClick = { username, floor -> openMention(reference, username, floor) },
                                    onImageClick = onImageClick,
                                    enabled = false
                                )
                            }
                            item {
                                TextButton(
                                    onClick = {
                                        showQuoteSheet = false
                                        if (showUserRepliesSheet) {
                                            showUserRepliesSheet = false
                                            viewModel.clearFilter()
                                        }
                                        val index = uiState.replies.indexOfFirst { it.id == reference.id }
                                        if (index >= 0) {
                                            quoteSource?.let { source ->
                                                val top = uiState.replies.getOrNull(listState.firstVisibleItemIndex - 1)
                                                returnPoint = ReplyReturnPoint(
                                                    source.id, source.getRowNum(), top?.id,
                                                    listState.firstVisibleItemScrollOffset
                                                )
                                            }
                                            scope.launch {
                                                listState.animateScrollToItem(index + 1)
                                                highlightedId = reference.id
                                            }
                                        }
                                    },
                                    enabled = uiState.replies.any { it.id == reference.id },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(stringResource(R.string.locate_referenced_reply))
                                }
                            }
                        }
                    }
                }
            }

        }
    }


@Composable
private fun BottomReplyInput(
    draft: ReplyDraft,
    focusRequester: FocusRequester,
    onSend: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
    ) {
        Column {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            draft.target?.let { target ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Reply, null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (target.floor > 0) {
                            stringResource(R.string.reply_to_floor, target.floor, target.username)
                        } else {
                            stringResource(R.string.reply_to_user, target.username)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 6.dp)
                    )
                    IconButton(
                        onClick = { draft.target = null },
                        enabled = !draft.sending,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Close, stringResource(R.string.remove_reply_target), Modifier.size(18.dp))
                    }
                }
            }
            if (draft.failed) {
                Text(
                    stringResource(R.string.reply_send_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(
                    start = 8.dp, end = 8.dp, bottom = 8.dp,
                    top = if (draft.target == null) 8.dp else 0.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = draft.text,
                    onValueChange = { draft.text = it },
                    readOnly = draft.sending,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    placeholder = { Text(stringResource(R.string.post_reply_hint)) }
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = onSend,
                    enabled = draft.text.isNotBlank() && !draft.sending,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    if (draft.sending) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.post_reply))
                    }
                }
            }
        }
    }
}
