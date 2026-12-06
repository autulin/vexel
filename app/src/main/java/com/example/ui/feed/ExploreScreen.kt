package com.example.ui.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Search
import com.example.ui.components.VexelIcons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.TopicSummary
import com.example.data.model.UserSession
import com.example.data.model.V2Tab
import com.example.ui.components.AutoHideFabContainer
import com.example.ui.components.AutoHideTopContainer
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.TopicSummaryCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: FeedViewModel,
    session: UserSession,
    isCheckingIn: Boolean,
    chromeVisible: Boolean = true,
    onShowChrome: () -> Unit = {},
    onTopicClick: (TopicSummary) -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit,
    onSearchClick: () -> Unit,
    onCreateTopicClick: () -> Unit,
    onCheckInClick: () -> Unit,
    onLoginClick: () -> Unit
) {
    val tabs = V2Tab.entries
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val tabStates by viewModel.tabStates.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(
        initialPage = tabs.indexOf(selectedTab).coerceAtLeast(0),
        pageCount = { tabs.size }
    )
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        onShowChrome()
        val tab = tabs[pagerState.currentPage]
        if (tab != selectedTab) {
            viewModel.selectTab(tab)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AutoHideTopContainer(visible = chromeVisible) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TopAppBar(
                        windowInsets = WindowInsets(0),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (session.isLoggedIn) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (session.checkedInToday) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                },
                                modifier = Modifier
                                    .testTag("explore_checkin_pill")
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(enabled = !isCheckingIn, onClick = onCheckInClick)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (session.checkedInToday) {
                                            VexelIcons.Verified
                                        } else {
                                            VexelIcons.EventAvailable
                                        },
                                        contentDescription = "签到状态",
                                        modifier = Modifier.size(14.dp),
                                        tint = if (session.checkedInToday) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        }
                                    )
                                    Text(
                                        text = when {
                                            isCheckingIn -> "签到中…"
                                            session.checkedInToday && session.consecutiveDays > 0 ->
                                                "已签 ${session.consecutiveDays}天"
                                            session.checkedInToday -> stringResource(R.string.action_checked_in)
                                            else -> stringResource(R.string.action_check_in)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (session.checkedInToday) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier.testTag("explore_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.nav_search)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )

            ScrollableTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = MaterialTheme.colorScheme.background,
                edgePadding = 12.dp,
                divider = {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = pagerState.currentPage == index
                    Tab(
                        selected = selected,
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                            viewModel.selectTab(tab)
                        },
                        modifier = Modifier.testTag("tab_${tab.key}"),
                        text = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    )
                }
            }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { page ->
                val tab = tabs[page]
                val state = tabStates[tab] ?: TabFeedState(isLoading = true)
                TabTopicPage(
                    tab = tab,
                    state = state,
                    isLoggedIn = session.isLoggedIn,
                    onRefresh = { viewModel.loadTab(tab, forceRefresh = true) },
                    onTopicClick = onTopicClick,
                    onNodeClick = onNodeClick,
                    onMemberClick = onMemberClick,
                    onLoginClick = onLoginClick
                )
            }
        }

        AutoHideFabContainer(
            visible = chromeVisible,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = onCreateTopicClick,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.action_new_topic)
                    )
                },
                text = { Text(stringResource(R.string.action_new_topic)) },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag("fab_create_topic")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabTopicPage(
    tab: V2Tab,
    state: TabFeedState,
    isLoggedIn: Boolean,
    onRefresh: () -> Unit,
    onTopicClick: (TopicSummary) -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit,
    onLoginClick: () -> Unit
) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        when {
            state.isLoading && state.topics.isEmpty() -> {
                TopicSkeletonList()
            }

            state.topics.isEmpty() && !isLoggedIn && (tab == V2Tab.NODES || tab == V2Tab.MEMBERS) -> {
                EditorialEmptyState(
                    title = "登录查看「${tab.label}」动态",
                    subtitle = "该分区包含您收藏的节点或关注的成员最新主题，登录 V2EX 账号后即可同步浏览。",
                    actionLabel = stringResource(R.string.action_login),
                    onAction = onLoginClick
                )
            }

            state.topics.isEmpty() && state.errorMessage != null -> {
                EditorialEmptyState(
                    title = "暂时无法加载帖子",
                    subtitle = state.errorMessage,
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = onRefresh
                )
            }

            state.topics.isEmpty() -> {
                EditorialEmptyState(
                    title = "当前分区暂无主题",
                    subtitle = "下拉刷新或切换其他分区看看社区正在讨论什么。",
                    actionLabel = stringResource(R.string.action_refresh),
                    onAction = onRefresh
                )
            }

            else -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(bottom = 84.dp)
                    ) {
                        item(key = "cache_banner_${tab.key}") {
                            AnimatedVisibility(visible = state.isFromCache) {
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
                                        contentDescription = "离线缓存",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "正在展示本地离线缓存 · 下拉可尝试刷新最新内容",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = state.topics,
                            key = { _, it -> "${tab.key}_${it.id}" }
                        ) { index, topic ->
                            TopicSummaryCard(
                                topic = topic,
                                showDivider = index < state.topics.lastIndex,
                                onClick = { onTopicClick(topic) },
                                onNodeClick = { onNodeClick(topic.nodeName, topic.nodeTitle) },
                                onAuthorClick = onMemberClick
                            )
                        }
                    }
                }
            }
        }
    }
}
