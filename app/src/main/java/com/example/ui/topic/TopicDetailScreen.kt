package com.example.ui.topic

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.components.AutoHideBottomContainer
import com.example.ui.components.AutoHideTopContainer
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.UserAvatar
import com.example.ui.components.rememberAutoHideNestedScrollConnection
import com.example.ui.theme.EditorialMonoFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicDetailScreen(
    viewModel: TopicDetailViewModel,
    isLoggedIn: Boolean,
    onBack: () -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit,
    onLoginClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    var lightboxState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    var chromeVisible by remember { mutableStateOf(true) }
    val autoHideConnection = rememberAutoHideNestedScrollConnection { visible ->
        chromeVisible = visible
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(autoHideConnection),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AutoHideTopContainer(visible = chromeVisible || state.detail == null) {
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
                                imageVector = if (detail.isFavorited) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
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
                )
            )
            }
        },
        bottomBar = {
            if (state.detail != null) {
                AutoHideBottomContainer(visible = chromeVisible || state.replyInput.isNotBlank()) {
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
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadTopic(isRefresh = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                state.isLoading && state.detail == null -> {
                    TopicSkeletonList(count = 4)
                }

                state.detail == null && state.errorMessage != null -> {
                    EditorialEmptyState(
                        title = "主题加载失败",
                        subtitle = state.errorMessage.orEmpty(),
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = { viewModel.loadTopic(isRefresh = true) }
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
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 28.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (detail.isFromCache) {
                                item(key = "offline_notice") {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CloudOff,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "当前正在阅读本地离线缓存",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "topic_article") {
                                TopicArticleHeaderAndBody(
                                    detail = detail,
                                    onImageClick = { images, idx -> lightboxState = images to idx }
                                )
                            }

                            if (detail.subtles.isNotEmpty()) {
                                items(detail.subtles, key = { "subtle_${it.index}" }) { subtle ->
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            0.75.dp,
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = subtle.headerText.ifBlank { "第 ${subtle.index} 条附言" },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            FormattedContentBlock(
                                                text = subtle.contentPlain,
                                                images = subtle.images,
                                                onImageClick = { imgs, idx -> lightboxState = imgs to idx }
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "replies_toolbar") {
                                RepliesControlToolbar(
                                    totalCount = detail.replies.size,
                                    onlyOp = state.onlyOp,
                                    sortMode = state.sortMode,
                                    onToggleOnlyOp = viewModel::toggleOnlyOp,
                                    onSelectSort = viewModel::setSortMode
                                )
                            }

                            if (displayedReplies.isEmpty()) {
                                item(key = "empty_replies") {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (state.onlyOp) "楼主暂未在此页发表回复" else "暂无回复，来抢沙发吧",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(24.dp)
                                        )
                                    }
                                }
                            } else {
                                items(displayedReplies, key = { it.id }) { reply ->
                                    ReplyCard(
                                        reply = reply,
                                        isHighlighted = state.highlightedFloor == reply.floor,
                                        onQuoteClick = { viewModel.quoteReply(reply) },
                                        onThankClick = { viewModel.thankReply(reply) },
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
                                            .padding(vertical = 6.dp),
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
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Forum,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "对话追踪 · @${conversation.targetUsername}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (conversation.threadReplies.isEmpty()) {
                    Text(
                        text = "未在当前页找到 @${conversation.targetUsername} 的关联楼层。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(conversation.threadReplies, key = { "conv_${it.id}" }) { r ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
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
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            UserAvatar(r.avatarUrl, r.author, size = 24.dp)
                                            Text(
                                                text = r.author,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                            if (r.isOp) {
                                                OpBadge()
                                            }
                                        }
                                        Text(
                                            text = "#${r.floor} · 点击定位",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = r.contentPlain,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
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
    onImageClick: (List<String>, Int) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SelectionContainer {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UserAvatar(detail.avatarUrl, detail.author, size = 36.dp)
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = detail.author.ifBlank { "匿名成员" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        OpBadge()
                    }
                    val meta = listOf(detail.createdText, detail.clicksText)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (detail.contentPlain.isNotBlank() || detail.contentImages.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                FormattedContentBlock(
                    text = detail.contentPlain,
                    images = detail.contentImages,
                    onImageClick = onImageClick
                )
            }
        }
    }
}

@Composable
private fun FormattedContentBlock(
    text: String,
    images: List<String>,
    onImageClick: (List<String>, Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    .padding(12.dp)
                            )
                        }
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = segment,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (images.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(images) { index, url ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(width = 220.dp, height = 156.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onImageClick(images, index) }
                            .testTag("topic_image_$index")
                    ) {
                        SubcomposeAsyncImage(
                            model = url,
                            contentDescription = "帖子内嵌图片，点击放大预览",
                            contentScale = ContentScale.Crop,
                            loading = {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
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
    onlyOp: Boolean,
    sortMode: ReplySortMode,
    onToggleOnlyOp: () -> Unit,
    onSelectSort: (ReplySortMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "全部回复 ($totalCount)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            FilterChip(
                selected = onlyOp,
                onClick = onToggleOnlyOp,
                label = { Text(stringResource(R.string.only_op)) },
                modifier = Modifier.testTag("filter_only_op")
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReplySortMode.entries.forEach { mode ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { onSelectSort(mode) },
                    label = { Text(mode.label) },
                    modifier = Modifier.testTag("reply_sort_${mode.name.lowercase()}")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReplyCard(
    reply: TopicReply,
    isHighlighted: Boolean,
    onQuoteClick: () -> Unit,
    onThankClick: () -> Unit,
    onMentionClick: (String) -> Unit,
    onImageClick: (List<String>, Int) -> Unit
) {
    val highThanks = reply.thanksCount >= 3
    val borderColor = when {
        isHighlighted -> MaterialTheme.colorScheme.primary
        highThanks -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
        reply.isOp -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }

    val containerColor = when {
        isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(if (isHighlighted) 1.5.dp else 0.75.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reply_card_${reply.floor}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    UserAvatar(reply.avatarUrl, reply.author, size = 28.dp)
                    Text(
                        text = reply.author,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (reply.isOp) {
                        OpBadge()
                    }
                    if (reply.timeText.isNotBlank()) {
                        Text(
                            text = reply.timeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "#${reply.floor}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            FormattedContentBlock(
                text = reply.contentPlain,
                images = reply.images,
                onImageClick = onImageClick
            )

            if (reply.mentionedUsers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    reply.mentionedUsers.forEach { mentioned ->
                        AssistChip(
                            onClick = { onMentionClick(mentioned) },
                            label = {
                                Text(
                                    text = "追踪 @$mentioned",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AlternateEmail,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("mention_chip_${reply.floor}_$mentioned")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onThankClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (reply.isThanked || reply.thanksCount > 0) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Outlined.FavoriteBorder
                        },
                        contentDescription = "感谢此回复",
                        modifier = Modifier.size(15.dp),
                        tint = if (reply.isThanked || highThanks) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = if (reply.thanksCount > 0) "${reply.thanksCount}" else "感谢",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (reply.isThanked || highThanks) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Spacer(modifier = Modifier.size(6.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onQuoteClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = "引用回复",
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "回复",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OpBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Text(
            text = "楼主",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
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
