package com.example.ui.topic

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import com.example.ui.components.VexelIcons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.model.ReplySortMode
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.UserAvatar
import com.example.ui.components.isHeaderAreaExposed
import com.example.ui.components.rememberScrollChromeState
import com.example.ui.components.scrollHideBottomBar
import com.example.ui.components.scrollHideTopBar
import com.example.ui.theme.EditorialMonoFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicDetailScreen(
    viewModel: TopicDetailViewModel,
    isLoggedIn: Boolean,
    onBack: () -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit,
    onLoginClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    var lightboxState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    val chromeState = rememberScrollChromeState()
    val pullToRefreshState = rememberPullToRefreshState()
    val density = LocalDensity.current

    val defaultTopBarPx = with(density) { 64.dp.toPx() }
    val defaultBottomBarPx = with(density) { 68.dp.toPx() }
    var topBarHeightPx by remember { mutableFloatStateOf(defaultTopBarPx) }
    var bottomBarHeightPx by remember { mutableFloatStateOf(defaultBottomBarPx) }
    val topBarHeightDp = with(density) { topBarHeightPx.toDp() }
    val bottomBarHeightDp = with(density) { bottomBarHeightPx.toDp() }
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val shouldLockExpanded = state.detail == null || state.replyInput.isNotBlank() || isImeVisible

    LaunchedEffect(topBarHeightPx, shouldLockExpanded) {
        chromeState.updateMaxOffset(topBarHeightPx)
        chromeState.isLockedExpanded = shouldLockExpanded
        chromeState.isHeaderAreaExposedProvider = {
            listState.isHeaderAreaExposed(topBarHeightPx)
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            val needsAuthAction = msg.contains("登录") || msg.contains("验证")
            val result = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = if (needsAuthAction) "去登录" else null
            )
            viewModel.clearFeedback()
            if (result == SnackbarResult.ActionPerformed) {
                onLoginClick()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(chromeState.nestedScrollConnection)
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadTopic(isRefresh = true) },
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = state.isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topBarHeightDp)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                state.isLoading && state.detail == null -> {
                    TopicSkeletonList(
                        count = 4,
                        modifier = Modifier.padding(top = topBarHeightDp)
                    )
                }

                state.detail == null && state.errorMessage != null -> {
                    EditorialEmptyState(
                        title = "主题加载失败",
                        subtitle = state.errorMessage.orEmpty(),
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = { viewModel.loadTopic(isRefresh = true) },
                        modifier = Modifier.padding(top = topBarHeightDp)
                    )
                }

                state.detail != null -> {
                    val detail = state.detail!!
                    val displayedReplies = state.displayedReplies
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 760.dp),
                            contentPadding = PaddingValues(
                                top = topBarHeightDp,
                                bottom = bottomBarHeightDp + 24.dp
                            )
                        ) {
                            if (detail.isFromCache) {
                                item(key = "offline_notice") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f))
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = VexelIcons.CloudOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "当前正在阅读本地离线缓存",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }

                            item(key = "topic_article") {
                                TopicArticleHeaderAndBody(
                                    detail = detail,
                                    onAuthorClick = {
                                        if (detail.author.isNotBlank()) {
                                            onMemberClick(detail.author, detail.avatarUrl)
                                        }
                                    },
                                    onImageClick = { images, idx -> lightboxState = images to idx }
                                )
                            }

                            if (detail.subtles.isNotEmpty()) {
                                items(detail.subtles, key = { "subtle_${it.index}" }) { subtle ->
                                    val accentColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp)
                                            .drawBehind {
                                                val stroke = 2.5.dp.toPx()
                                                drawLine(
                                                    color = accentColor,
                                                    start = Offset(stroke / 2f, 2.dp.toPx()),
                                                    end = Offset(stroke / 2f, size.height - 2.dp.toPx()),
                                                    strokeWidth = stroke
                                                )
                                            }
                                            .padding(start = 10.dp, top = 2.dp, bottom = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = subtle.headerText.ifBlank { "第 ${subtle.index} 条附言" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        FormattedContentBlock(
                                            text = subtle.contentPlain,
                                            images = subtle.images,
                                            isReply = true,
                                            onImageClick = { imgs, idx -> lightboxState = imgs to idx }
                                        )
                                    }
                                }
                            }

                            item(key = "replies_toolbar") {
                                RepliesControlToolbar(
                                    totalCount = detail.replies.size,
                                    thankedCount = state.thankedReplyCount,
                                    onlyOp = state.onlyOp,
                                    sortMode = state.sortMode,
                                    isPartialApiFallback = detail.isPartialApiFallback,
                                    hasAnyMentions = state.hasAnyMentions,
                                    onToggleOnlyOp = viewModel::toggleOnlyOp,
                                    onSelectSort = viewModel::setSortMode,
                                    onRetryFullLoad = { viewModel.loadTopic(page = detail.currentPage, isRefresh = true) }
                                )
                            }

                            if (displayedReplies.isEmpty()) {
                                item(key = "empty_replies") {
                                    Text(
                                        text = if (state.onlyOp) "楼主暂未在此页发表回复" else "暂无回复，来抢沙发吧",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 24.dp)
                                    )
                                }
                            } else {
                                val mentionCounts = state.replyMentionCounts
                                val hotIds = state.hotReplyIds
                                val isPopularMode = state.sortMode == ReplySortMode.POPULAR
                                itemsIndexed(displayedReplies, key = { _, item -> item.id }) { index, reply ->
                                    ReplyItemRow(
                                        reply = reply,
                                        isHighlighted = state.highlightedFloor == reply.floor,
                                        isPopularMode = isPopularMode,
                                        isHotReply = reply.id in hotIds,
                                        mentionCount = mentionCounts[reply.id] ?: 0,
                                        showDivider = index < displayedReplies.lastIndex,
                                        onQuoteClick = { viewModel.quoteReply(reply) },
                                        onThankClick = { viewModel.thankReply(reply) },
                                        onAuthorClick = {
                                            if (reply.author.isNotBlank()) {
                                                onMemberClick(reply.author, reply.avatarUrl)
                                            }
                                        },
                                        onMentionClick = { username ->
                                            viewModel.openMentionConversation(reply, username)
                                        },
                                        onImageClick = { imgs, idx -> lightboxState = imgs to idx }
                                    )
                                }
                            }

                            if (detail.totalPages > 1) {
                                item(key = "page_switcher") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            enabled = detail.currentPage > 1,
                                            onClick = { viewModel.loadTopic(page = detail.currentPage - 1) }
                                        ) {
                                            Text("上一页")
                                        }
                                        Text(
                                            text = "${detail.currentPage} / ${detail.totalPages}",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        OutlinedButton(
                                            enabled = detail.currentPage < detail.totalPages,
                                            onClick = { viewModel.loadTopic(page = detail.currentPage + 1) }
                                        ) {
                                            Text("下一页")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        TopAppBar(
            windowInsets = WindowInsets(0),
            title = {
                val nodeTitle = state.detail?.nodeTitle ?: state.initialNodeTitle
                val nodeName = state.detail?.nodeName.orEmpty()
                if (nodeTitle.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = nodeName.isNotBlank()) {
                                onNodeClick(nodeName, nodeTitle)
                            }
                    ) {
                        Text(
                            text = nodeTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Text("主题详情", style = MaterialTheme.typography.titleMedium)
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("topic_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
            },
            actions = {
                val detail = state.detail
                if (detail != null) {
                    IconButton(
                        onClick = viewModel::thankTopic,
                        modifier = Modifier.testTag("topic_thank_button")
                    ) {
                        Icon(
                            imageVector = if (detail.isThanked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "感谢主题",
                            tint = if (detail.isThanked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = viewModel::toggleFavorite,
                        modifier = Modifier.testTag("topic_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (detail.isFavorited) VexelIcons.BookmarkFilled else VexelIcons.BookmarkBorder,
                            contentDescription = if (detail.isFavorited) "取消收藏" else "收藏主题",
                            tint = if (detail.isFavorited) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "${detail.title}\nhttps://www.v2ex.com/t/${detail.id}")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "分享 V2EX 主题"))
                        },
                        modifier = Modifier.testTag("topic_share_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "分享主题")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { size ->
                    if (size.height > 0) {
                        topBarHeightPx = size.height.toFloat()
                    }
                }
                .scrollHideTopBar(chromeState) { topBarHeightPx }
                .background(MaterialTheme.colorScheme.background)
        )

        if (state.detail != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            bottomBarHeightPx = size.height.toFloat()
                        }
                    }
                    .scrollHideBottomBar(chromeState) { bottomBarHeightPx }
            ) {
                ReplyInputBar(
                    isLoggedIn = isLoggedIn,
                    replyInput = state.replyInput,
                    isSubmitting = state.isSubmittingReply,
                    onInputChange = viewModel::updateReplyInput,
                    onSend = viewModel::submitReply,
                    onLoginClick = onLoginClick
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = if (state.detail != null) {
                        with(density) { (bottomBarHeightPx * (1f - chromeState.collapseFraction)).toDp() }
                    } else {
                        0.dp
                    }
                )
        )
    }

    // @Mention conversation tracking modal bottom sheet
    val conversation = state.conversation
    if (conversation != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissConversation,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = VexelIcons.Forum,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "对话追踪 · @${conversation.targetUsername}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                if (conversation.threadReplies.isEmpty()) {
                    Text(
                        text = "未在当前页找到 @${conversation.targetUsername} 的关联楼层。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp)
                    ) {
                        itemsIndexed(conversation.threadReplies, key = { _, it -> "conv_${it.id}" }) { idx, r ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.dismissConversation()
                                        viewModel.highlightFloor(r.floor)
                                        val targetIdx = state.displayedReplies.indexOfFirst { it.floor == r.floor }
                                        if (targetIdx >= 0) {
                                            coroutineScope.launch {
                                                // Offset accounts for article + subtle + toolbar items
                                                val offset = 2 + (state.detail?.subtles?.size ?: 0) +
                                                    if (state.detail?.isFromCache == true) 1 else 0
                                                listState.animateScrollToItem(offset + targetIdx)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(enabled = r.author.isNotBlank()) {
                                                viewModel.dismissConversation()
                                                onMemberClick(r.author, r.avatarUrl)
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        UserAvatar(r.avatarUrl, r.author, size = 22.dp)
                                        Text(
                                            text = r.author,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (r.isOp) {
                                            OpBadge()
                                        }
                                    }
                                    Text(
                                        text = "#${r.floor} · 定位",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = r.contentPlain,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(start = 28.dp)
                                )
                            }
                            if (idx < conversation.threadReplies.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 44.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Zoomable fullscreen image lightbox
    val activeLightbox = lightboxState
    if (activeLightbox != null) {
        ImageLightboxDialog(
            imageUrls = activeLightbox.first,
            initialIndex = activeLightbox.second,
            onDismiss = { lightboxState = null }
        )
    }
}

@Composable
private fun TopicArticleHeaderAndBody(
    detail: TopicDetail,
    onAuthorClick: () -> Unit,
    onImageClick: (List<String>, Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SelectionContainer {
            Text(
                text = detail.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = detail.author.isNotBlank(), onClick = onAuthorClick)
                    .padding(vertical = 2.dp, horizontal = 2.dp)
                    .testTag("topic_author_header")
            ) {
                UserAvatar(detail.avatarUrl, detail.author, size = 24.dp)
                Text(
                    text = detail.author.ifBlank { "匿名成员" },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OpBadge()
            val meta = listOf(detail.createdText, detail.clicksText)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (detail.contentPlain.isNotBlank() || detail.contentImages.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            FormattedContentBlock(
                text = detail.contentPlain,
                images = detail.contentImages,
                isReply = false,
                onImageClick = onImageClick
            )
        }
    }
}

@Composable
private fun FormattedContentBlock(
    text: String,
    images: List<String>,
    isReply: Boolean = false,
    onImageClick: (List<String>, Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (isReply) 6.dp else 8.dp)) {
        if (text.isNotBlank()) {
            val segments = remember(text) { splitCodeBlocks(text) }
            segments.forEach { (isCode, segment) ->
                if (isCode) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                text = segment,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = EditorialMonoFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(if (isReply) 8.dp else 10.dp)
                            )
                        }
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = segment,
                            style = if (isReply) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (images.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(images) { index, url ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(
                                width = if (isReply) 136.dp else 196.dp,
                                height = if (isReply) 96.dp else 136.dp
                            )
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onImageClick(images, index) }
                            .testTag("topic_image_$index")
                    ) {
                        SubcomposeAsyncImage(
                            model = url,
                            contentDescription = "帖子内嵌图片，点击放大预览",
                            contentScale = ContentScale.Crop,
                            loading = {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RepliesControlToolbar(
    totalCount: Int,
    thankedCount: Int,
    onlyOp: Boolean,
    sortMode: ReplySortMode,
    isPartialApiFallback: Boolean,
    hasAnyMentions: Boolean,
    onToggleOnlyOp: () -> Unit,
    onSelectSort: (ReplySortMode) -> Unit,
    onRetryFullLoad: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        HorizontalDivider(
            thickness = 4.dp,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "回复 $totalCount",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (thankedCount > 0) {
                    Text(
                        text = "♥ $thankedCount",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ReplySortMode.entries.forEach { mode ->
                    val selected = sortMode == mode
                    CompactTogglePill(
                        label = mode.label,
                        selected = selected,
                        onClick = { onSelectSort(mode) },
                        testTag = "reply_sort_${mode.name.lowercase()}"
                    )
                }

                Spacer(modifier = Modifier.size(2.dp))

                CompactTogglePill(
                    label = stringResource(R.string.only_op),
                    selected = onlyOp,
                    onClick = onToggleOnlyOp,
                    isAccent = true,
                    testTag = "filter_only_op"
                )
            }
        }

        val statusHint = when {
            isPartialApiFallback -> stringResource(R.string.notice_partial_api_no_thanks)
            sortMode == ReplySortMode.POPULAR && totalCount > 0 && thankedCount == 0 && hasAnyMentions ->
                stringResource(R.string.notice_popular_by_mentions)
            sortMode == ReplySortMode.POPULAR && totalCount > 0 && thankedCount == 0 ->
                stringResource(R.string.notice_popular_no_thanks)
            else -> null
        }

        if (statusHint != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = statusHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (isPartialApiFallback) {
                    Text(
                        text = stringResource(R.string.action_retry),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onRetryFullLoad)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("retry_full_topic_load")
                    )
                }
            }
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun CompactTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    isAccent: Boolean = false,
    testTag: String
) {
    val bgColor = when {
        selected && isAccent -> MaterialTheme.colorScheme.tertiaryContainer
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    }
    val textColor = when {
        selected && isAccent -> MaterialTheme.colorScheme.onTertiaryContainer
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReplyItemRow(
    reply: TopicReply,
    isHighlighted: Boolean,
    isPopularMode: Boolean,
    isHotReply: Boolean,
    mentionCount: Int,
    showDivider: Boolean,
    onQuoteClick: () -> Unit,
    onThankClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onMentionClick: (String) -> Unit,
    onImageClick: (List<String>, Int) -> Unit
) {
    val highThanks = reply.thanksCount >= 3
    val hasThanks = reply.thanksCount > 0 || reply.isThanked
    val showHotAccent = isPopularMode && isHotReply
    val accentBarColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
    val rowBg = when {
        isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        showHotAccent -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.background
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .then(
                if (showHotAccent) {
                    Modifier.drawBehind {
                        val stroke = 2.5.dp.toPx()
                        drawLine(
                            color = accentBarColor,
                            start = Offset(stroke / 2f, 4.dp.toPx()),
                            end = Offset(stroke / 2f, size.height - 4.dp.toPx()),
                            strokeWidth = stroke
                        )
                    }
                } else {
                    Modifier
                }
            )
            .testTag("reply_card_${reply.floor}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            UserAvatar(
                avatarUrl = reply.avatarUrl,
                username = reply.author,
                size = 26.dp,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clickable(enabled = reply.author.isNotBlank(), onClick = onAuthorClick)
                    .testTag("reply_avatar_${reply.floor}")
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Single-line compact header with inline floor, thank, and quote actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp)
                    ) {
                        Text(
                            text = reply.author,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(enabled = reply.author.isNotBlank(), onClick = onAuthorClick)
                                .testTag("reply_author_${reply.floor}")
                        )
                        if (reply.isOp) {
                            OpBadge()
                        }
                        if (isHotReply && (isPopularMode || highThanks)) {
                            HotReplyBadge()
                        }
                        if (reply.timeText.isNotBlank()) {
                            Text(
                                text = reply.timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "#${reply.floor}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                        if (isPopularMode && reply.thanksCount == 0 && mentionCount > 0) {
                            Text(
                                text = "· ${mentionCount}提及",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val thankPillBg = when {
                            reply.isThanked || highThanks -> MaterialTheme.colorScheme.tertiaryContainer
                            reply.thanksCount > 0 -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)
                            else -> MaterialTheme.colorScheme.background.copy(alpha = 0f)
                        }
                        val thankTint = if (hasThanks) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        }
                        val thankTextColor = if (reply.isThanked || highThanks) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(thankPillBg)
                                .clickable(onClick = onThankClick)
                                .padding(
                                    horizontal = if (hasThanks) 7.dp else 6.dp,
                                    vertical = 3.dp
                                )
                                .testTag("reply_thank_${reply.floor}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (hasThanks) {
                                    Icons.Filled.Favorite
                                } else {
                                    Icons.Outlined.FavoriteBorder
                                },
                                contentDescription = "感谢此回复",
                                modifier = Modifier.size(13.dp),
                                tint = thankTint
                            )
                            if (reply.thanksCount > 0) {
                                Text(
                                    text = "${reply.thanksCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = thankTextColor
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onQuoteClick)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = VexelIcons.Reply,
                                contentDescription = "引用回复",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                }

                FormattedContentBlock(
                    text = reply.contentPlain,
                    images = reply.images,
                    isReply = true,
                    onImageClick = onImageClick
                )

                if (reply.mentionedUsers.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        reply.mentionedUsers.forEach { mentioned ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onMentionClick(mentioned) }
                                    .testTag("mention_chip_${reply.floor}_$mentioned")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = VexelIcons.AlternateEmail,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = mentioned,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 52.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
            )
        }
    }
}

@Composable
private fun OpBadge() {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Text(
            text = "楼主",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 0.5.dp)
        )
    }
}

@Composable
private fun HotReplyBadge() {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
    ) {
        Text(
            text = stringResource(R.string.badge_hot_reply),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.tertiary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 0.5.dp)
        )
    }
}

@Composable
private fun ReplyInputBar(
    isLoggedIn: Boolean,
    replyInput: String,
    isSubmitting: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onLoginClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    ) {
        if (!isLoggedIn) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onLoginClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "登录 V2EX 账号即可参与回复与感谢讨论",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "去登录",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = replyInput,
                    onValueChange = onInputChange,
                    placeholder = { Text(stringResource(R.string.reply_hint)) },
                    maxLines = 4,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reply_text_input")
                )

                IconButton(
                    onClick = onSend,
                    enabled = replyInput.isNotBlank() && !isSubmitting,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = if (replyInput.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(14.dp)
                        )
                        .testTag("reply_send_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.action_send_reply),
                            tint = if (replyInput.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun splitCodeBlocks(input: String): List<Pair<Boolean, String>> {
    val result = mutableListOf<Pair<Boolean, String>>()
    val parts = input.split("```")
    parts.forEachIndexed { idx, part ->
        val trimmed = part.trim()
        if (trimmed.isNotEmpty()) {
            val isCode = idx % 2 == 1
            result.add(isCode to trimmed)
        }
    }
    return result
}
