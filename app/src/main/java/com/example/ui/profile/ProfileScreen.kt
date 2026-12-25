package com.example.ui.profile

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import com.example.BuildConfig
import com.example.ui.components.VexelIcons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.SessionExpiryNotice
import com.example.data.model.ThemeMode
import com.example.data.model.UserSession
import com.example.ui.components.ScrollChromeState
import com.example.ui.components.UserAvatar
import com.example.ui.components.isHeaderAreaExposed
import com.example.ui.components.scrollHideTopBar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    chromeState: ScrollChromeState,
    isActive: Boolean = true,
    bottomContentPadding: Dp = 0.dp,
    onLoginClick: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val sessionExpiryNotice by viewModel.sessionExpiryNotice.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val history by viewModel.browseHistory.collectAsStateWithLifecycle()
    val cachedCount by viewModel.cachedTopicCount.collectAsStateWithLifecycle()
    val isCheckingIn by viewModel.isCheckingIn.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    val defaultTopBarPx = with(density) { 64.dp.toPx() }
    var topBarHeightPx by remember { mutableFloatStateOf(defaultTopBarPx) }
    val topBarHeightDp = with(density) { topBarHeightPx.toDp() }

    LaunchedEffect(isActive, topBarHeightPx) {
        if (isActive) {
            chromeState.updateMaxOffset(topBarHeightPx)
            chromeState.isLockedExpanded = false
            chromeState.isHeaderAreaExposedProvider = {
                listState.isHeaderAreaExposed(topBarHeightPx)
            }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setCheckInNotifications(granted)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarHeightDp + 16.dp,
                    bottom = bottomContentPadding + 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "account_card") {
                    AccountHeroCard(
                        session = session,
                        expiryNotice = sessionExpiryNotice,
                        lastCheckInSummary = prefs.lastCheckInSummary,
                        isCheckingIn = isCheckingIn,
                        onLoginClick = onLoginClick,
                        onDismissExpiry = viewModel::dismissSessionExpiryNotice,
                        onCheckInClick = viewModel::performManualCheckIn,
                        onLogoutClick = viewModel::logout
                    )
                }

                item(key = "reading_section") {
                    SectionCard(title = "阅读记录与离线缓存") {
                        SettingsActionRow(
                            icon = VexelIcons.History,
                            title = "浏览历史",
                            subtitle = "最近阅读的 ${history.size} 篇主题",
                            onClick = onOpenHistory,
                            testTag = "profile_history_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsActionRow(
                            icon = VexelIcons.CleaningServices,
                            title = "清理离线缓存",
                            subtitle = "当前已缓存 $cachedCount 篇主题正文与回复（断网可读）",
                            onClick = viewModel::clearOfflineCache,
                            testTag = "profile_clear_cache_row"
                        )
                    }
                }

                item(key = "checkin_section") {
                    SectionCard(title = "每日自动签到") {
                        SettingsToggleRow(
                            icon = VexelIcons.EventAvailable,
                            title = "启动时自动签到",
                            subtitle = "每次打开应用检测并静默领取当日铜币奖励",
                            checked = prefs.autoCheckInOnLaunch,
                            onCheckedChange = viewModel::setAutoCheckInOnLaunch,
                            testTag = "switch_auto_checkin_launch"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsToggleRow(
                            icon = VexelIcons.Schedule,
                            title = "每日后台自动签到",
                            subtitle = "通过系统 WorkManager 在联网时自动后台续签",
                            checked = prefs.dailyBackgroundCheckIn,
                            onCheckedChange = viewModel::setDailyBackgroundCheckIn,
                            testTag = "switch_daily_bg_checkin"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsToggleRow(
                            icon = VexelIcons.NotificationsActive,
                            title = "后台签到与登录提醒",
                            subtitle = "在后台领取每日奖励或检测到网页登录过期时发送通知提醒",
                            checked = prefs.checkInNotifications,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setCheckInNotifications(enabled)
                                }
                            },
                            testTag = "switch_checkin_notif"
                        )
                    }
                }

                item(key = "theme_section") {
                    SectionCard(title = "外观、暗黑模式与排版") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = VexelIcons.DarkMode,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text("深浅色模式", style = MaterialTheme.typography.titleSmall)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = prefs.themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingsToggleRow(
                                icon = VexelIcons.Palette,
                                title = "Material You 动态取色",
                                subtitle = "根据系统壁纸自动融合高雅阅读色板",
                                checked = prefs.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                                testTag = "switch_dynamic_color"
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsToggleRow(
                            icon = VexelIcons.DarkMode,
                            title = "纯黑 AMOLED 暗黑模式",
                            subtitle = "在深色模式下使用纯黑背景以降低 OLED 屏幕功耗",
                            checked = prefs.amoledDark,
                            onCheckedChange = viewModel::setAmoledDark,
                            testTag = "switch_amoled_dark"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = VexelIcons.FormatSize,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text("阅读字号缩放", style = MaterialTheme.typography.titleSmall)
                                }
                                Text(
                                    text = "${(prefs.fontScale * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = prefs.fontScale,
                                onValueChange = { viewModel.setFontScale(it) },
                                valueRange = 0.85f..1.25f,
                                steps = 7,
                                modifier = Modifier.testTag("slider_font_scale")
                            )
                        }
                    }
                }

                item(key = "about_section") {
                    SectionCard(title = "关于") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("profile_version_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "当前安装版本",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.testTag("profile_version_text")
                            )
                        }
                    }
                }
            }
        }

        TopAppBar(
            windowInsets = WindowInsets(0),
            title = {
                Text(
                    text = stringResource(R.string.nav_profile),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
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
    }
}

@Composable
private fun AccountHeroCard(
    session: UserSession,
    expiryNotice: SessionExpiryNotice?,
    lastCheckInSummary: String,
    isCheckingIn: Boolean,
    onLoginClick: () -> Unit,
    onDismissExpiry: () -> Unit,
    onCheckInClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = 0.75.dp,
            color = if (!session.isLoggedIn && expiryNotice != null) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!session.isLoggedIn) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (expiryNotice != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_session_expired_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = VexelIcons.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (expiryNotice.username.isNotBlank()) {
                                        "账号 @${expiryNotice.username} 登录已过期"
                                    } else {
                                        "V2EX 网页登录已过期"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = expiryNotice.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                )
                            }
                            TextButton(
                                onClick = onDismissExpiry,
                                modifier = Modifier.testTag("profile_dismiss_expiry_button")
                            ) {
                                Text(
                                    text = "忽略",
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
                Image(
                    painter = painterResource(id = R.drawable.img_editorial_hero_1796534929846),
                    contentDescription = stringResource(R.string.cd_hero_art),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7f)
                        .clip(MaterialTheme.shapes.medium)
                )
                Text(
                    text = if (expiryNotice != null) "重新登录你的 V2EX 账号" else "登录你的 V2EX 账号",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "通过 V2EX 网页安全登录，完整支持两步验证（2FA）与人机校验，解锁自动签到、发帖回复、收藏主题与关注列表。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onLoginClick,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_login_button")
                ) {
                    Text(if (expiryNotice != null) "重新网页登录" else "网页登录 V2EX")
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    UserAvatar(session.avatarUrl, session.username, size = 56.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.username,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (session.gold > 0 || session.silver > 0 || session.bronze > 0) {
                            Text(
                                text = "财富：${session.gold} 金 · ${session.silver} 银 · ${session.bronze} 铜",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (lastCheckInSummary.isNotBlank()) {
                            Text(
                                text = lastCheckInSummary,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCheckInClick,
                        enabled = !isCheckingIn,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_checkin_button")
                    ) {
                        if (isCheckingIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = if (session.checkedInToday) VexelIcons.Verified else VexelIcons.EventAvailable,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (session.checkedInToday) "今日已签" else "立即签到")
                        }
                    }

                    OutlinedButton(
                        onClick = onLogoutClick,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag("profile_logout_button")
                    ) {
                        Icon(
                            imageVector = VexelIcons.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(stringResource(R.string.action_logout))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp)
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
