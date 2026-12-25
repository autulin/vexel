package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import com.example.ui.components.VexelIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.di.AppContainer
import com.example.ui.auth.AuthViewModel
import com.example.ui.auth.WebLoginScreen
import com.example.ui.components.rememberScrollChromeState
import com.example.ui.components.scrollHideBottomBar
import com.example.ui.compose.CreateTopicScreen
import com.example.ui.compose.CreateTopicViewModel
import com.example.ui.feed.ExploreScreen
import com.example.ui.feed.FeedViewModel
import com.example.ui.member.MemberProfileScreen
import com.example.ui.member.MemberProfileViewModel
import com.example.ui.navigation.BrowseHistoryRoute
import com.example.ui.navigation.CreateTopicRoute
import com.example.ui.navigation.ExploreRoute
import com.example.ui.navigation.MemberProfileRoute
import com.example.ui.navigation.NodeTopicsRoute
import com.example.ui.navigation.NodesRoute
import com.example.ui.navigation.ProfileRoute
import com.example.ui.navigation.SearchRoute
import com.example.ui.navigation.TopicDetailRoute
import com.example.ui.navigation.WebLoginRoute
import com.example.ui.nodes.NodeTopicsScreen
import com.example.ui.nodes.NodeTopicsViewModel
import com.example.ui.nodes.NodesScreen
import com.example.ui.nodes.NodesViewModel
import com.example.ui.profile.BrowseHistoryScreen
import com.example.ui.profile.ProfileScreen
import com.example.ui.profile.ProfileViewModel
import com.example.ui.search.SearchScreen
import com.example.ui.search.SearchViewModel
import com.example.ui.topic.TopicDetailScreen
import com.example.ui.topic.TopicDetailViewModel

private data class TopLevelNavItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun V2ReaderApp(container: AppContainer) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val feedViewModel: FeedViewModel = viewModel(
        factory = FeedViewModel.factory(container.topicRepository)
    )
    val nodesViewModel: NodesViewModel = viewModel(
        factory = NodesViewModel.factory(container.topicRepository)
    )
    val searchViewModel: SearchViewModel = viewModel(
        factory = SearchViewModel.factory(container.searchRepository, container.topicRepository)
    )
    val profileViewModel: ProfileViewModel = viewModel(
        factory = ProfileViewModel.factory(
            authRepository = container.authRepository,
            topicRepository = container.topicRepository,
            preferencesRepository = container.preferencesRepository,
            dailyCheckInManager = container.dailyCheckInManager
        )
    )

    val session by profileViewModel.session.collectAsStateWithLifecycle()
    val sessionExpiryNotice by profileViewModel.sessionExpiryNotice.collectAsStateWithLifecycle()
    val isCheckingIn by profileViewModel.isCheckingIn.collectAsStateWithLifecycle()
    val toastMessage by profileViewModel.toastMessage.collectAsStateWithLifecycle()
    var dismissedExpiryDialogAt by rememberSaveable { mutableLongStateOf(0L) }

    fun openWebLogin() {
        navController.navigate(WebLoginRoute) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(Unit) {
        profileViewModel.performAutoCheckInOnLaunch()
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            profileViewModel.consumeToast()
        }
    }

    val topLevelItems = remember {
        listOf(
            TopLevelNavItem(ExploreRoute, R.string.nav_explore, VexelIcons.ExploreFilled, VexelIcons.ExploreOutlined, "nav_explore"),
            TopLevelNavItem(NodesRoute, R.string.nav_nodes, VexelIcons.GridViewFilled, VexelIcons.GridViewOutlined, "nav_nodes"),
            TopLevelNavItem(SearchRoute, R.string.nav_search, Icons.Filled.Search, Icons.Outlined.Search, "nav_search"),
            TopLevelNavItem(ProfileRoute, R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevel = currentDestination?.let { dest ->
        dest.hasRoute<ExploreRoute>() ||
            dest.hasRoute<NodesRoute>() ||
            dest.hasRoute<SearchRoute>() ||
            dest.hasRoute<ProfileRoute>()
    } ?: true

    val chromeState = rememberScrollChromeState()

    LaunchedEffect(currentDestination?.route) {
        chromeState.isLockedExpanded = false
        chromeState.isHeaderAreaExposedProvider = { false }
        chromeState.expand(animate = true)
    }

    fun navigateTopLevel(route: Any) {
        chromeState.expand(animate = true)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val navBarsBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val defaultBottomBarPx = with(density) { 80.dp.toPx() } + navBarsBottomPx
    var measuredBottomBarPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val useNavRail = maxWidth >= 600.dp
        val showBottomNav = isTopLevel && !useNavRail
        val effectiveBottomBarPx = if (measuredBottomBarPx > 0.5f) measuredBottomBarPx else defaultBottomBarPx
        val bottomOverlayPaddingDp = if (showBottomNav) {
            with(density) { effectiveBottomBarPx.toDp() }
        } else {
            0.dp
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            val appliedPadding = if (showBottomNav) {
                // On top-level phone screens, let lists scroll full-bleed behind the sliding
                // NavigationBar so hiding/showing the bar never resizes the viewport.
                PaddingValues(
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    top = innerPadding.calculateTopPadding(),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                    bottom = 0.dp
                )
            } else {
                innerPadding
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(appliedPadding)
                    .consumeWindowInsets(appliedPadding)
                    .then(if (isTopLevel) Modifier.nestedScroll(chromeState.nestedScrollConnection) else Modifier)
            ) {
                if (isTopLevel && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        topLevelItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            val showExpiredBadge = item.route == ProfileRoute && sessionExpiryNotice != null && !session.isLoggedIn
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (showExpiredBadge) {
                                                Badge(containerColor = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ExploreRoute
                    ) {
                        composable<ExploreRoute> {
                            ExploreScreen(
                                viewModel = feedViewModel,
                                session = session,
                                isCheckingIn = isCheckingIn,
                                chromeState = chromeState,
                                isActive = currentDestination?.hasRoute<ExploreRoute>() ?: true,
                                bottomContentPadding = bottomOverlayPaddingDp,
                                onTopicClick = { topic ->
                                    navController.navigate(
                                        TopicDetailRoute(topic.id, topic.title, topic.nodeTitle)
                                    )
                                },
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                },
                                onMemberClick = { username, avatar ->
                                    navController.navigate(MemberProfileRoute(username, avatar))
                                },
                                onSearchClick = { navigateTopLevel(SearchRoute) },
                                onCreateTopicClick = {
                                    navController.navigate(CreateTopicRoute())
                                },
                                onCheckInClick = profileViewModel::performManualCheckIn,
                                onLoginClick = ::openWebLogin
                            )
                        }

                        composable<NodesRoute> {
                            NodesScreen(
                                viewModel = nodesViewModel,
                                chromeState = chromeState,
                                isActive = currentDestination?.hasRoute<NodesRoute>() == true,
                                bottomContentPadding = bottomOverlayPaddingDp,
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                }
                            )
                        }

                        composable<SearchRoute> {
                            SearchScreen(
                                viewModel = searchViewModel,
                                chromeState = chromeState,
                                isActive = currentDestination?.hasRoute<SearchRoute>() == true,
                                bottomContentPadding = bottomOverlayPaddingDp,
                                onTopicClick = { id, title, nodeTitle ->
                                    navController.navigate(TopicDetailRoute(id, title, nodeTitle))
                                },
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                },
                                onMemberClick = { username, avatar ->
                                    navController.navigate(MemberProfileRoute(username, avatar))
                                }
                            )
                        }

                        composable<ProfileRoute> {
                            ProfileScreen(
                                viewModel = profileViewModel,
                                chromeState = chromeState,
                                isActive = currentDestination?.hasRoute<ProfileRoute>() == true,
                                bottomContentPadding = bottomOverlayPaddingDp,
                                onLoginClick = ::openWebLogin,
                                onOpenHistory = { navController.navigate(BrowseHistoryRoute) }
                            )
                        }

                        composable<TopicDetailRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<TopicDetailRoute>()
                            val detailViewModel: TopicDetailViewModel = viewModel(
                                key = "topic_${route.topicId}",
                                factory = TopicDetailViewModel.factory(
                                    topicId = route.topicId,
                                    initialTitle = route.initialTitle,
                                    initialNodeTitle = route.initialNodeTitle,
                                    repo = container.topicRepository
                                )
                            )
                            TopicDetailScreen(
                                viewModel = detailViewModel,
                                isLoggedIn = session.isLoggedIn,
                                onBack = { navController.popBackStack() },
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                },
                                onMemberClick = { username, avatar ->
                                    navController.navigate(MemberProfileRoute(username, avatar))
                                },
                                onLoginClick = ::openWebLogin
                            )
                        }

                        composable<NodeTopicsRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<NodeTopicsRoute>()
                            val nodeTopicsViewModel: NodeTopicsViewModel = viewModel(
                                key = "node_${route.nodeName}",
                                factory = NodeTopicsViewModel.factory(
                                    nodeName = route.nodeName,
                                    nodeTitle = route.nodeTitle,
                                    repo = container.topicRepository
                                )
                            )
                            NodeTopicsScreen(
                                viewModel = nodeTopicsViewModel,
                                onBack = { navController.popBackStack() },
                                onTopicClick = { topic ->
                                    navController.navigate(
                                        TopicDetailRoute(topic.id, topic.title, topic.nodeTitle)
                                    )
                                },
                                onMemberClick = { username, avatar ->
                                    navController.navigate(MemberProfileRoute(username, avatar))
                                },
                                onCreateInNode = { name, title ->
                                    navController.navigate(CreateTopicRoute(name, title))
                                }
                            )
                        }

                        composable<WebLoginRoute> {
                            val authViewModel: AuthViewModel = viewModel(
                                factory = AuthViewModel.factory(
                                    authRepository = container.authRepository,
                                    checkInManager = container.dailyCheckInManager
                                )
                            )
                            WebLoginScreen(
                                expiryReason = sessionExpiryNotice?.reason,
                                onUserAgentResolved = container::updateWebViewUserAgent,
                                onBack = { navController.popBackStack() },
                                onSyncCookies = { cb -> authViewModel.syncFromWebView(cb) },
                                onLoginCompleted = {
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable<CreateTopicRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<CreateTopicRoute>()
                            val composeViewModel: CreateTopicViewModel = viewModel(
                                factory = CreateTopicViewModel.factory(
                                    initialNodeName = route.initialNodeName,
                                    initialNodeTitle = route.initialNodeTitle,
                                    repo = container.topicRepository
                                )
                            )
                            CreateTopicScreen(
                                viewModel = composeViewModel,
                                isLoggedIn = session.isLoggedIn,
                                onBack = { navController.popBackStack() },
                                onLoginClick = ::openWebLogin,
                                onTopicPublished = { newId, title, nodeTitle ->
                                    navController.navigate(TopicDetailRoute(newId, title, nodeTitle)) {
                                        popUpTo<CreateTopicRoute> { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<BrowseHistoryRoute> {
                            BrowseHistoryScreen(
                                viewModel = profileViewModel,
                                onBack = { navController.popBackStack() },
                                onTopicClick = { id, title, nodeTitle ->
                                    navController.navigate(TopicDetailRoute(id, title, nodeTitle))
                                }
                            )
                        }

                        composable<MemberProfileRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<MemberProfileRoute>()
                            val memberViewModel: MemberProfileViewModel = viewModel(
                                key = "member_${route.username}",
                                factory = MemberProfileViewModel.factory(
                                    username = route.username,
                                    initialAvatarUrl = route.initialAvatarUrl,
                                    repo = container.topicRepository
                                )
                            )
                            MemberProfileScreen(
                                viewModel = memberViewModel,
                                onBack = { navController.popBackStack() },
                                onTopicClick = { id, title, nodeTitle ->
                                    navController.navigate(TopicDetailRoute(id, title, nodeTitle))
                                },
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showBottomNav) {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            measuredBottomBarPx = size.height.toFloat()
                        }
                    }
                    .scrollHideBottomBar(chromeState) { effectiveBottomBarPx }
            ) {
                topLevelItems.forEach { item ->
                    val selected = currentDestination?.hasRoute(item.route::class) == true
                    val showExpiredBadge = item.route == ProfileRoute && sessionExpiryNotice != null && !session.isLoggedIn
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateTopLevel(item.route) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (showExpiredBadge) {
                                        Badge(containerColor = MaterialTheme.colorScheme.error)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = stringResource(item.labelRes)
                                )
                            }
                        },
                        label = { Text(stringResource(item.labelRes)) },
                        modifier = Modifier.testTag(item.testTag)
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(
                    if (showBottomNav) {
                        Modifier.padding(
                            bottom = with(density) {
                                (effectiveBottomBarPx * (1f - chromeState.collapseFraction)).toDp()
                            }
                        )
                    } else {
                        Modifier.navigationBarsPadding()
                    }
                )
        )

        val activeExpiry = sessionExpiryNotice
        val isOnWebLogin = currentDestination?.hasRoute<WebLoginRoute>() == true
        if (activeExpiry != null && !session.isLoggedIn && !isOnWebLogin && activeExpiry.detectedAt != dismissedExpiryDialogAt) {
            AlertDialog(
                onDismissRequest = { dismissedExpiryDialogAt = activeExpiry.detectedAt },
                icon = {
                    Icon(
                        imageVector = VexelIcons.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text("V2EX 网页登录已过期") },
                text = {
                    val accountPrefix = if (activeExpiry.username.isNotBlank()) {
                        "账号 @${activeExpiry.username} 的 "
                    } else {
                        ""
                    }
                    Text(
                        text = "${accountPrefix}V2EX 网页登录状态已失效（${activeExpiry.reason}）。\n\n重新登录后即可继续发帖、回复、感谢以及每日自动签到。"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            dismissedExpiryDialogAt = activeExpiry.detectedAt
                            openWebLogin()
                        },
                        modifier = Modifier.testTag("session_expired_relogin_button")
                    ) {
                        Text("去网页登录")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { dismissedExpiryDialogAt = activeExpiry.detectedAt },
                        modifier = Modifier.testTag("session_expired_later_button")
                    ) {
                        Text("稍后再说")
                    }
                }
            )
        }
    }
}
