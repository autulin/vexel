package com.example.ui.search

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import com.example.ui.components.VexelIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.SearchResultItem
import com.example.data.model.SearchSort
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.ScrollChromeState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.isHeaderAreaExposed
import com.example.ui.components.scrollHideTopBar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    chromeState: ScrollChromeState,
    isActive: Boolean = true,
    bottomContentPadding: Dp = 0.dp,
    onTopicClick: (topicId: Int, title: String, nodeTitle: String) -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    var showFilterDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    val defaultTopBarPx = with(density) { 64.dp.toPx() }
    val defaultTotalHeaderPx = with(density) { 184.dp.toPx() }
    var topBarHeightPx by remember { mutableFloatStateOf(defaultTopBarPx) }
    var totalHeaderHeightPx by remember { mutableFloatStateOf(defaultTotalHeaderPx) }
    val totalHeaderHeightDp = with(density) { totalHeaderHeightPx.toDp() }
    val shouldLockExpanded = !state.hasSearched || state.isLoading || state.results.isEmpty()

    LaunchedEffect(isActive, topBarHeightPx) {
        if (isActive) {
            chromeState.updateMaxOffset(topBarHeightPx)
        }
    }

    LaunchedEffect(isActive, shouldLockExpanded, topBarHeightPx) {
        if (isActive) {
            chromeState.isLockedExpanded = shouldLockExpanded
            chromeState.isHeaderAreaExposedProvider = {
                listState.isHeaderAreaExposed(topBarHeightPx)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        when {
            state.isLoading -> {
                TopicSkeletonList(
                    count = 5,
                    modifier = Modifier.padding(top = totalHeaderHeightDp, bottom = bottomContentPadding)
                )
            }

            !state.hasSearched -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = totalHeaderHeightDp + 12.dp,
                            bottom = bottomContentPadding + 12.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (history.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "最近搜索",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = viewModel::clearHistory) {
                                Icon(VexelIcons.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("清空")
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            history.forEach { item ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        keyboard?.hide()
                                        viewModel.executeSearch(item.query)
                                    },
                                    label = { Text(item.query) },
                                    leadingIcon = {
                                        Icon(VexelIcons.History, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "删除记录",
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { viewModel.deleteHistoryItem(item.query) }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    EditorialEmptyState(
                        title = "探索 V2EX 全部讨论",
                        subtitle = "支持 Sov2ex 毫秒级全文检索，可按综合相关或时间排序，并通过右上角筛选项按节点或作者精准定位。"
                    )
                }
            }

            state.errorMessage != null -> {
                EditorialEmptyState(
                    title = "搜索暂时不可用",
                    subtitle = state.errorMessage.orEmpty(),
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = { viewModel.executeSearch() },
                    modifier = Modifier.padding(top = totalHeaderHeightDp, bottom = bottomContentPadding)
                )
            }

            state.results.isEmpty() -> {
                EditorialEmptyState(
                    title = "未找到相关主题",
                    subtitle = "尝试更换关键词，或清除节点/作者筛选条件后重试。",
                    modifier = Modifier.padding(top = totalHeaderHeightDp, bottom = bottomContentPadding)
                )
            }

            else -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(
                            top = totalHeaderHeightDp,
                            bottom = bottomContentPadding + 24.dp
                        )
                    ) {
                        item(key = "search_stats") {
                            Text(
                                text = "共找到 ${state.totalCount} 条相关主题（耗时 ${state.tookMs} ms）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
                            )
                        }

                        itemsIndexed(state.results, key = { _, it -> it.topicId }) { index, item ->
                            SearchResultCard(
                                item = item,
                                showDivider = index < state.results.lastIndex,
                                onClick = { onTopicClick(item.topicId, item.title, item.nodeTitle) },
                                onAuthorClick = if (item.author.isNotBlank()) {
                                    { onMemberClick(item.author, "") }
                                } else null
                            )
                        }

                        if (state.results.size < state.totalCount) {
                            item(key = "search_load_more") {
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
                                            onClick = viewModel::loadMore,
                                            modifier = Modifier.testTag("search_load_more_button")
                                        ) {
                                            Text("加载更多结果")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { size ->
                    if (size.height > 0) {
                        totalHeaderHeightPx = size.height.toFloat()
                    }
                }
                .scrollHideTopBar(chromeState) { topBarHeightPx }
                .background(MaterialTheme.colorScheme.background)
                .padding(bottom = 4.dp)
        ) {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Text(
                        text = "Sov2ex 全文搜索",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(
                        onClick = { showFilterDialog = true },
                        modifier = Modifier.testTag("search_filter_button")
                    ) {
                        Icon(
                            imageVector = VexelIcons.Tune,
                            contentDescription = "高级筛选"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier.onSizeChanged { size ->
                    if (size.height > 0) {
                        topBarHeightPx = size.height.toFloat()
                    }
                }
            )

            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.query.isNotBlank()) {
                            IconButton(onClick = { viewModel.updateQuery("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "清空搜索词")
                            }
                        }
                        TextButton(
                            onClick = {
                                keyboard?.hide()
                                viewModel.executeSearch()
                            },
                            modifier = Modifier.testTag("search_submit_button")
                        ) {
                            Text("搜索")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        viewModel.executeSearch()
                    }
                ),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("search_query_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Sort & active filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchSort.entries) { sort ->
                    FilterChip(
                        selected = state.sort == sort,
                        onClick = { viewModel.updateSort(sort) },
                        label = { Text(sort.label) },
                        modifier = Modifier.testTag("search_sort_${sort.apiValue}")
                    )
                }
                if (state.nodeFilter.isNotBlank()) {
                    item {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.updateFilters("", state.authorFilter) },
                            label = { Text("节点: ${state.nodeFilter}") },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = "清除节点筛选", modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
                if (state.authorFilter.isNotBlank()) {
                    item {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.updateFilters(state.nodeFilter, "") },
                            label = { Text("作者: ${state.authorFilter}") },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = "清除作者筛选", modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }

            // Instant matching node suggestions
            if (state.matchingNodes.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.matchingNodes, key = { it.name }) { node ->
                        AssistChip(
                            onClick = { onNodeClick(node.name, node.title) },
                            label = { Text("直达节点 · ${node.title}") },
                            leadingIcon = {
                                Icon(VexelIcons.Tag, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }
        }
    }

    if (showFilterDialog) {
        var nodeInput by remember { mutableStateOf(state.nodeFilter) }
        var authorInput by remember { mutableStateOf(state.authorFilter) }
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            title = { Text("高级搜索筛选") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = nodeInput,
                        onValueChange = { nodeInput = it },
                        label = { Text("指定节点英文名（如 python,apple）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = authorInput,
                        onValueChange = { authorInput = it },
                        label = { Text("精确匹配作者用户名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateFilters(nodeInput, authorInput)
                        showFilterDialog = false
                    }
                ) {
                    Text("应用筛选")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFilterDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResultItem,
    showDivider: Boolean = true,
    onClick: () -> Unit,
    onAuthorClick: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_result_${item.topicId}")
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.snippet.isNotBlank()) {
                Text(
                    text = item.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = item.author,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .then(if (onAuthorClick != null) Modifier.clickable(onClick = onAuthorClick) else Modifier)
                            .padding(vertical = 2.dp)
                    )
                    if (item.createdText.isNotBlank()) {
                        Text(
                            text = "· ${item.createdText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.nodeTitle.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = item.nodeTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = VexelIcons.ChatBubbleOutline,
                                contentDescription = "回复数",
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = item.replyCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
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
