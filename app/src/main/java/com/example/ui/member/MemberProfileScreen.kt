package com.example.ui.member

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.MemberProfile
import com.example.data.model.MemberReplyItem
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.TopicSummaryCard
import com.example.ui.components.UserAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberProfileScreen(
    viewModel: MemberProfileViewModel,
    onBack: () -> Unit,
    onTopicClick: (topicId: Int, title: String, nodeTitle: String) -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Text(
                        text = "@${state.profile?.username ?: state.username}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("member_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val name = state.profile?.username ?: state.username
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "@$name 的 V2EX 主页\nhttps://www.v2ex.com/member/$name")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "分享 V2EX 成员"))
                        },
                        modifier = Modifier.testTag("member_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "分享成员主页"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadProfile(isRefresh = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                state.isLoading && state.profile == null -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        MemberHeaderSkeleton(
                            username = state.username,
                            avatarUrl = state.initialAvatarUrl
                        )
                        HorizontalDivider(
                            thickness = 4.dp,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        TopicSkeletonList(count = 5)
                    }
                }

                state.profile == null && state.errorMessage != null -> {
                    EditorialEmptyState(
                        title = "无法加载成员资料",
                        subtitle = state.errorMessage.orEmpty(),
                        actionLabel = stringResource(R.string.action_retry),
                        onAction = { viewModel.loadProfile(isRefresh = true) }
                    )
                }

                state.profile != null -> {
                    val profile = state.profile!!
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp),
                            contentPadding = PaddingValues(bottom = 28.dp)
                        ) {
                            item(key = "member_header") {
                                MemberProfileHeader(
                                    profile = profile,
                                    fallbackAvatarUrl = state.initialAvatarUrl,
                                    isTogglingFollow = state.isTogglingFollow,
                                    onToggleFollow = viewModel::toggleFollow,
                                    onOpenExternalUrl = { url ->
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    }
                                )
                            }

                            item(key = "member_tabs") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    HorizontalDivider(
                                        thickness = 4.dp,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                    val tabs = MemberProfileTab.entries
                                    val selectedIndex = tabs.indexOf(state.selectedTab).coerceAtLeast(0)
                                    TabRow(
                                        selectedTabIndex = selectedIndex,
                                        containerColor = MaterialTheme.colorScheme.background,
                                        divider = {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            )
                                        }
                                    ) {
                                        tabs.forEach { tab ->
                                            val count = when (tab) {
                                                MemberProfileTab.TOPICS -> profile.topics.size
                                                MemberProfileTab.REPLIES -> profile.replies.size
                                            }
                                            val label = if (count > 0) "${tab.label} ($count)" else tab.label
                                            val selected = state.selectedTab == tab
                                            Tab(
                                                selected = selected,
                                                onClick = { viewModel.selectTab(tab) },
                                                modifier = Modifier.testTag("member_tab_${tab.name.lowercase()}"),
                                                text = {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            when (state.selectedTab) {
                                MemberProfileTab.TOPICS -> {
                                    if (profile.topicsHidden) {
                                        item(key = "topics_hidden") {
                                            MemberTabEmptyHint(text = stringResource(R.string.member_topics_hidden))
                                        }
                                    } else if (profile.topics.isEmpty()) {
                                        item(key = "topics_empty") {
                                            MemberTabEmptyHint(text = stringResource(R.string.member_no_topics))
                                        }
                                    } else {
                                        itemsIndexed(profile.topics, key = { _, t -> "mt_${t.id}" }) { idx, topic ->
                                            TopicSummaryCard(
                                                topic = topic,
                                                showDivider = idx < profile.topics.lastIndex,
                                                onClick = { onTopicClick(topic.id, topic.title, topic.nodeTitle) },
                                                onNodeClick = if (topic.nodeName.isNotBlank()) {
                                                    { onNodeClick(topic.nodeName, topic.nodeTitle) }
                                                } else null
                                            )
                                        }
                                    }
                                }

                                MemberProfileTab.REPLIES -> {
                                    if (profile.replies.isEmpty()) {
                                        item(key = "replies_empty") {
                                            MemberTabEmptyHint(text = stringResource(R.string.member_no_replies))
                                        }
                                    } else {
                                        itemsIndexed(
                                            profile.replies,
                                            key = { idx, r -> "mr_${r.topicId}_$idx" }
                                        ) { idx, reply ->
                                            MemberReplyRow(
                                                item = reply,
                                                showDivider = idx < profile.replies.lastIndex,
                                                onClick = {
                                                    onTopicClick(reply.topicId, reply.topicTitle, reply.nodeTitle)
                                                },
                                                onNodeClick = if (reply.nodeName.isNotBlank()) {
                                                    { onNodeClick(reply.nodeName, reply.nodeTitle) }
                                                } else null
                                            )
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
}

@Composable
private fun MemberHeaderSkeleton(
    username: String,
    avatarUrl: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        UserAvatar(avatarUrl = avatarUrl, username = username, size = 54.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = username,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "正在加载个人主页…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberProfileHeader(
    profile: MemberProfile,
    fallbackAvatarUrl: String,
    isTogglingFollow: Boolean,
    onToggleFollow: () -> Unit,
    onOpenExternalUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box {
                UserAvatar(
                    avatarUrl = profile.avatarUrl.ifBlank { fallbackAvatarUrl },
                    username = profile.username,
                    size = 54.dp
                )
                if (profile.isOnline) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile.username,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (profile.isOnline) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "在线",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                val metaLine = listOf(profile.memberNumber, profile.joinedText)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (profile.followPath != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (profile.isFollowing) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = !isTogglingFollow, onClick = onToggleFollow)
                        .testTag("member_follow_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isTogglingFollow) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = if (profile.isFollowing) "已关注" else "+ 关注",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (profile.isFollowing) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }
                    }
                }
            }
        }

        if (profile.tagline.isNotBlank()) {
            Text(
                text = profile.tagline,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (profile.bio.isNotBlank() && profile.bio != profile.tagline) {
            Text(
                text = profile.bio,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val hasBadges = profile.location.isNotBlank() || profile.github.isNotBlank() || profile.website.isNotBlank()
        if (hasBadges) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (profile.location.isNotBlank()) {
                    MemberMetaChip(label = profile.location)
                }
                if (profile.github.isNotBlank()) {
                    MemberMetaChip(
                        label = "GitHub · ${profile.github}",
                        onClick = { onOpenExternalUrl("https://github.com/${profile.github}") }
                    )
                }
                if (profile.website.isNotBlank()) {
                    val cleanHost = profile.website
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .trimEnd('/')
                    MemberMetaChip(
                        label = cleanHost,
                        onClick = { onOpenExternalUrl(profile.website) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MemberMetaChip(
    label: String,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun MemberReplyRow(
    item: MemberReplyItem,
    showDivider: Boolean,
    onClick: () -> Unit,
    onNodeClick: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("member_reply_${item.topicId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (item.nodeTitle.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .then(if (onNodeClick != null) Modifier.clickable(onClick = onNodeClick) else Modifier)
                        ) {
                            Text(
                                text = item.nodeTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (item.topicAuthor.isNotBlank()) {
                        Text(
                            text = "回复 ${item.topicAuthor}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (item.replyTimeText.isNotBlank()) {
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = item.replyTimeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                }
            }

            Text(
                text = item.topicTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.replyContent.isNotBlank()) {
                Text(
                    text = item.replyContent,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
            )
        }
    }
}

@Composable
private fun MemberTabEmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 28.dp)
    )
}
