package com.example.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import com.example.ui.components.VexelIcons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.EditorialEmptyState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTopicScreen(
    viewModel: CreateTopicViewModel,
    isLoggedIn: Boolean,
    onBack: () -> Unit,
    onLoginClick: () -> Unit,
    onTopicPublished: (topicId: Int, title: String, nodeTitle: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showNodePicker by remember { mutableStateOf(false) }

    LaunchedEffect(state.publishedTopicId) {
        val id = state.publishedTopicId
        if (id != null) {
            onTopicPublished(id, state.title, state.selectedNodeTitle)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text("发布新主题") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("compose_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    if (isLoggedIn) {
                        IconButton(
                            onClick = viewModel::togglePreviewMode,
                            modifier = Modifier.testTag("compose_preview_toggle")
                        ) {
                            Icon(
                                imageVector = if (state.isPreviewMode) Icons.Outlined.Edit else VexelIcons.Visibility,
                                contentDescription = if (state.isPreviewMode) "返回编辑" else "预览排版"
                            )
                        }
                        Button(
                            onClick = viewModel::publish,
                            enabled = !state.isPublishing,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("compose_publish_button")
                        ) {
                            if (state.isPublishing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(stringResource(R.string.action_publish))
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (!isLoggedIn) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                EditorialEmptyState(
                    title = "登录后即可发布新主题",
                    subtitle = "发布 V2EX 主题需要登录账号会话，支持网页安全登录与两步验证。",
                    actionLabel = stringResource(R.string.action_web_login),
                    onAction = onLoginClick
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Node picker trigger
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { showNodePicker = true }
                        .testTag("compose_select_node_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = VexelIcons.Tag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (state.selectedNodeTitle.isNotBlank()) {
                                    "${state.selectedNodeTitle} (/go/${state.selectedNodeName})"
                                } else {
                                    "点击选择目标节点（必选）"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (state.selectedNodeTitle.isNotBlank()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = "更改",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Syntax chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.syntax == "markdown",
                        onClick = { viewModel.setSyntax("markdown") },
                        label = { Text("Markdown 语法") }
                    )
                    FilterChip(
                        selected = state.syntax == "default",
                        onClick = { viewModel.setSyntax("default") },
                        label = { Text("纯文本模式") }
                    )
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (state.isPreviewMode) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = state.title.ifBlank { "（未填写标题）" },
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = state.content.ifBlank { "（正文为空，可仅通过标题发起讨论）" },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = viewModel::updateTitle,
                        label = { Text("主题标题") },
                        placeholder = { Text("简明扼要地描述你的问题或分享…") },
                        singleLine = false,
                        maxLines = 3,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compose_title_input")
                    )

                    OutlinedTextField(
                        value = state.content,
                        onValueChange = viewModel::updateContent,
                        label = { Text("正文内容（选填）") },
                        placeholder = { Text("支持 Markdown 排版、代码块与链接…") },
                        minLines = 9,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compose_content_input")
                    )
                }
            }
        }
    }

    if (showNodePicker) {
        var filterText by remember { mutableStateOf("") }
        val filtered = remember(filterText, state.allNodes) {
            val q = filterText.trim().lowercase()
            if (q.isBlank()) state.allNodes.take(40)
            else state.allNodes.filter {
                it.title.lowercase().contains(q) || it.name.lowercase().contains(q)
            }.take(40)
        }

        ModalBottomSheet(
            onDismissRequest = { showNodePicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "选择发布节点",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    placeholder = { Text("搜索节点名称或英文标识…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.name }) { node ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable {
                                    viewModel.selectNode(node.name, node.title)
                                    showNodePicker = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(node.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "/go/${node.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
