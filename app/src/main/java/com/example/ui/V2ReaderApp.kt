package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import com.example.ui.components.VexelIcons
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.ui.components.AutoHideBottomContainer
import com.example.ui.components.rememberAutoHideNestedScrollConnection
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
import com.example.ui.auth.LoginScreen
import com.example.ui.auth.WebLoginScreen
import com.example.ui.compose.CreateTopicScreen
import com.example.ui.compose.CreateTopicViewModel
import com.example.ui.feed.ExploreScreen
import com.example.ui.feed.FeedViewModel
import com.example.ui.member.MemberProfileScreen
import com.example.ui.member.MemberProfileViewModel
import com.example.ui.navigation.BrowseHistoryRoute
import com.example.ui.navigation.CreateTopicRoute
import com.example.ui.navigation.ExploreRoute
import com.example.ui.navigation.LoginRoute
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
    val isCheckingIn by profileViewModel.isCheckingIn.collectAsStateWithLifecycle()
    val toastMessage by profileViewModel.toastMessage.collectAsStateWithLifecycle()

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

    var chromeVisible by remember { mutableStateOf(true) }

    LaunchedEffect(currentDestination?.route) {
        chromeVisible = true
    }

    val autoHideConnection = rememberAutoHideNestedScrollConnection { visible ->
        chromeVisible = visible
    }

    fun navigateTopLevel(route: Any) {
        chromeVisible = true
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (isTopLevel && !useNavRail) {
                    AutoHideBottomContainer(visible = chromeVisible) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            topLevelItems.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .then(if (isTopLevel) Modifier.nestedScroll(autoHideConnection) else Modifier)
            ) {
                if (isTopLevel && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        topLevelItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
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
                                chromeVisible = chromeVisible,
                                onShowChrome = { chromeVisible = true },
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
                                onLoginClick = { navController.navigate(LoginRoute) }
                            )
                        }

                        composable<NodesRoute> {
                            NodesScreen(
                                viewModel = nodesViewModel,
                                chromeVisible = chromeVisible,
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                }
                            )
                        }

                        composable<SearchRoute> {
                            SearchScreen(
                                viewModel = searchViewModel,
                                chromeVisible = chromeVisible,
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
                                chromeVisible = chromeVisible,
                                onLoginClick = { navController.navigate(LoginRoute) },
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
                                onLoginClick = { navController.navigate(LoginRoute) }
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

                        composable<LoginRoute> {
                            val authViewModel: AuthViewModel = viewModel(
                                factory = AuthViewModel.factory(
                                    authRepository = container.authRepository,
                                    checkInManager = container.dailyCheckInManager
                                )
                            )
                            LoginScreen(
                                viewModel = authViewModel,
                                onBack = { navController.popBackStack() },
                                onOpenWebLogin = { navController.navigate(WebLoginRoute) },
                                onLoginSuccess = {
                                    navController.popBackStack()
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
                                onBack = { navController.popBackStack() },
                                onSyncCookies = { cb -> authViewModel.syncFromWebView(cb) },
                                onLoginCompleted = {
                                    navController.popBackStack(LoginRoute, inclusive = true)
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
                                onLoginClick = { navController.navigate(LoginRoute) },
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
    }
}
