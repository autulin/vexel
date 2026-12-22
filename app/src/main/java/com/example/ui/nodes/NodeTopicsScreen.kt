package com.example.ui.nodes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.TopicSummary
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.TopicSummaryCard
import com.example.ui.components.VexelIcons
import com.example.ui.components.isHeaderAreaExposed
import com.example.ui.components.rememberScrollChromeState
import com.example.ui.components.scrollHideFab
import com.example.ui.components.scrollHideTopBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeTopicsScreen(
    viewModel: NodeTopicsViewModel,
    onBack: () -> Unit,
    onTopicClick: (TopicSummary) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit,
    onCreateInNode: (nodeName: String, nodeTitle: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val chromeState = rememberScrollChromeState()
    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val density = LocalDensity.current

    val defaultTopBarPx = with(density) { 64.dp.toPx() }
    var topBarHeightPx by remember { mutableFloatStateOf(defaultTopBarPx) }
    val topBarHeightDp = with(density) { topBarHeightPx.toDp() }
    val fabSlideDistancePx = with(density) { 96.dp.toPx() }

    LaunchedEffect(topBarHeightPx, state.topics.isEmpty()) {
        chromeState.updateMaxOffset(topBarHeightPx)
        chromeState.isLockedExpanded = state.topics.isEmpty()
        chromeState.isHeaderAreaExposedProvider = {
            listState.isHeaderAreaExposed(topBarHeightPx)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(chromeState.nestedScrollConnection)
    ) {
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.topics.isNotEmpty(),
            onRefresh = viewModel::refresh,
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = state.isLoading && state.topics.isNotEmpty(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topBarHeightDp)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                state.isLoading && state.topics.isEmpty() -> TopicSkeletonList(
                    modifier = Modifier.padding(top = topBarHeightDp)
                )
                state.topics.isEmpty() && state.errorMessage != null -> EditorialEmptyState(
                    title = "无法获取节点帖子",
                    subtitle = state.errorMessage.orEmpty(),
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = viewModel::refresh,
                    modifier = Modifier.padding(top = topBarHeightDp)
                )
                state.topics.isEmpty() -> EditorialEmptyState(
                    title = "该节点暂无公开主题",
                    subtitle = "可以下拉刷新或登录账号后查看受限节点。",
                    actionLabel = stringResource(R.string.action_refresh),
                    onAction = viewModel::refresh,
                    modifier = Modifier.padding(top = topBarHeightDp)
                )
                else -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp),
                            contentPadding = PaddingValues(top = topBarHeightDp, bottom = 84.dp)
                        ) {
                            itemsIndexed(state.topics, key = { _, it -> it.id }) { index, topic ->
                                TopicSummaryCard(
                                    topic = topic,
                                    showDivider = index < state.topics.lastIndex,
                                    onClick = { onTopicClick(topic) },
                                    onAuthorClick = onMemberClick
                                )
                            }
                            item(key = "load_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (state.isLoadingMore) {
                                        CircularProgressIndicator()
                                    } else {
                                        OutlinedButton(
                                            onClick = viewModel::loadNextPage,
                                            modifier = Modifier.testTag("node_load_more_button")
                                        ) {
                                            Text("加载下一页 (第 ${state.page + 1} 页)")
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
                Column {
                    Text(
                        text = state.nodeTitle.ifBlank { state.nodeName },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "/go/${state.nodeName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("node_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = viewModel::toggleFavorite,
                    modifier = Modifier.testTag("node_favorite_button")
                ) {
                    Icon(
                        imageVector = if (state.isFavorite) Icons.Filled.Star else VexelIcons.StarBorder,
                        contentDescription = if (state.isFavorite) "取消收藏" else "收藏节点",
                        tint = if (state.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                    )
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

        FloatingActionButton(
            onClick = { onCreateInNode(state.nodeName, state.nodeTitle) },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .scrollHideFab(chromeState) { fabSlideDistancePx }
                .testTag("node_create_topic_fab")
        ) {
            Icon(Icons.Filled.Edit, contentDescription = "在此节点发帖")
        }
    }
}
