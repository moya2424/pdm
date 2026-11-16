package pt.traillink.app.ui.shell

import android.net.Uri
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pt.traillink.app.MainActivity
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.di.AppContainer
import pt.traillink.app.ui.auth.AuthScreen
import pt.traillink.app.ui.chat.ChatScreen
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.createpost.CreatePostScreen
import pt.traillink.app.ui.createtrail.CreateTrailScreen
import pt.traillink.app.ui.explore.ExploreScreen
import pt.traillink.app.ui.favourites.FavouritesScreen
import pt.traillink.app.ui.feed.FeedScreen
import pt.traillink.app.ui.groups.GroupsScreen
import pt.traillink.app.ui.notifications.NotificationsScreen
import pt.traillink.app.ui.postdetail.PostDetailScreen
import pt.traillink.app.ui.profile.ProfileScreen
import pt.traillink.app.ui.settings.SettingsScreen
import pt.traillink.app.ui.traildetail.TrailDetailScreen

object Routes {
    const val EXPLORE = "explore"
    const val FEED = "feed"
    const val CREATE = "create"
    const val GROUPS = "groups"
    const val PROFILE = "profile"
    const val AUTH = "auth"
    const val SETTINGS = "settings"
    const val NOTIFICATIONS = "notifications"
    const val CREATE_TRAIL = "create-trail"
    const val CREATE_POST = "create-post?trailId={trailId}"

    fun trail(id: String) = "trail/${Uri.encode(id)}"
    fun post(id: String) = "post/${Uri.encode(id)}"
    fun chat(trailId: String) = "chat/${Uri.encode(trailId)}"
    fun person(id: String) = "person/${Uri.encode(id)}"
    fun favourites(ownerId: String, listId: String) =
        "favourites/${Uri.encode(ownerId)}/${Uri.encode(listId)}"

    fun createPost(trailId: String?): String =
        if (trailId.isNullOrBlank()) "create-post" else "create-post?trailId=${Uri.encode(trailId)}"
}

private val topLevelRoutes = setOf(
    Routes.EXPLORE,
    Routes.FEED,
    Routes.CREATE,
    Routes.GROUPS,
    Routes.PROFILE,
)

/**
 * Navigation shell for the native Android client. The five bottom tabs mirror the
 * product idea: discover trails, see moments, publish, talk in trail groups and
 * manage your profile. Detail screens are pushed on top and hide the bar.
 */
@Composable
fun TrailLinkApp(
    container: AppContainer,
    destination: String?,
    onDestinationConsumed: () -> Unit,
) {
    val repository = container.repository
    val navController = rememberNavController()
    val session by repository.session.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in topLevelRoutes
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var unreadCount by remember { mutableIntStateOf(0) }

    val openAuth: () -> Unit = {
        navController.navigate(Routes.AUTH) { launchSingleTop = true }
    }
    val openNotifications: () -> Unit = { navController.navigate(Routes.NOTIFICATIONS) }
    val openSettings: () -> Unit = { navController.navigate(Routes.SETTINGS) }
    val openTrail: (String) -> Unit = { navController.navigate(Routes.trail(it)) }
    val openPost: (String) -> Unit = { navController.navigate(Routes.post(it)) }
    val openPerson: (String) -> Unit = { navController.navigate(Routes.person(it)) }

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(currentRoute, session?.user?.id) {
        if (session?.user == null) {
            unreadCount = 0
            return@LaunchedEffect
        }
        when (val result = repository.getNotifications()) {
            is LoadResult.Success -> unreadCount = result.data.count { !it.read }
            is LoadResult.Error -> Unit
        }
    }

    LaunchedEffect(session?.user?.id) {
        if (session?.user == null) return@LaunchedEffect
        while (true) {
            delay(60_000)
            when (val result = repository.getNotifications()) {
                is LoadResult.Success -> unreadCount = result.data.count { !it.read }
                is LoadResult.Error -> Unit
            }
        }
    }

    LaunchedEffect(destination) {
        if (destination == MainActivity.DESTINATION_NOTIFICATIONS) {
            navController.navigate(Routes.NOTIFICATIONS) { launchSingleTop = true }
            onDestinationConsumed()
        } else if (destination == MainActivity.DESTINATION_CREATE_TRAIL) {
            // Tapped the GPS recording notification: back to the trail being recorded.
            navController.navigate(Routes.CREATE_TRAIL) { launchSingleTop = true }
            onDestinationConsumed()
        }
    }

    CompositionLocalProvider(
        LocalNotify provides { message ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        TabItem(
                            route = Routes.EXPLORE,
                            currentRoute = currentRoute,
                            icon = Icons.Rounded.Explore,
                            label = "Explorar",
                            onClick = { navigateTab(Routes.EXPLORE) },
                        )
                        TabItem(
                            route = Routes.FEED,
                            currentRoute = currentRoute,
                            icon = Icons.Rounded.AutoAwesome,
                            label = "Momentos",
                            onClick = { navigateTab(Routes.FEED) },
                        )
                        TabItem(
                            route = Routes.CREATE,
                            currentRoute = currentRoute,
                            icon = Icons.Rounded.AddCircle,
                            label = "Criar",
                            onClick = { navigateTab(Routes.CREATE) },
                        )
                        TabItem(
                            route = Routes.GROUPS,
                            currentRoute = currentRoute,
                            icon = Icons.Rounded.Forum,
                            label = "Grupos",
                            onClick = { navigateTab(Routes.GROUPS) },
                        )
                        TabItem(
                            route = Routes.PROFILE,
                            currentRoute = currentRoute,
                            icon = Icons.Rounded.Person,
                            label = "Perfil",
                            onClick = { navigateTab(Routes.PROFILE) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Routes.EXPLORE,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                composable(Routes.EXPLORE) {
                    ExploreScreen(
                        repository = repository,
                        locationTracker = container.locationTracker,
                        unreadCount = unreadCount,
                        onOpenTrail = openTrail,
                        onOpenPerson = openPerson,
                        onOpenNotifications = openNotifications,
                        onOpenSettings = openSettings,
                        onRequireAuth = openAuth,
                    )
                }

                composable(Routes.FEED) {
                    FeedScreen(
                        repository = repository,
                        unreadCount = unreadCount,
                        onOpenNotifications = openNotifications,
                        onOpenSettings = openSettings,
                        onOpenPost = openPost,
                        onOpenTrail = openTrail,
                        onOpenPerson = openPerson,
                        onRequireAuth = openAuth,
                        onCreatePost = { trailId ->
                            navController.navigate(Routes.createPost(trailId))
                        },
                    )
                }

                composable(Routes.CREATE) {
                    CreateHubScreen(
                        repository = repository,
                        unreadCount = unreadCount,
                        onOpenNotifications = openNotifications,
                        onOpenSettings = openSettings,
                        onCreateTrail = { navController.navigate(Routes.CREATE_TRAIL) },
                        onCreateMoment = { navController.navigate(Routes.createPost(null)) },
                    )
                }

                composable(Routes.GROUPS) {
                    GroupsScreen(
                        repository = repository,
                        unreadCount = unreadCount,
                        onOpenNotifications = openNotifications,
                        onOpenSettings = openSettings,
                        onOpenChat = { navController.navigate(Routes.chat(it)) },
                        onOpenTrail = openTrail,
                        onRequireAuth = openAuth,
                        onExplore = { navigateTab(Routes.EXPLORE) },
                    )
                }

                composable(Routes.PROFILE) {
                    ProfileScreen(
                        repository = repository,
                        userId = session?.user?.id.orEmpty(),
                        unreadCount = unreadCount,
                        onBack = null,
                        onOpenNotifications = openNotifications,
                        onOpenSettings = openSettings,
                        onOpenTrail = openTrail,
                        onOpenPost = openPost,
                        onOpenList = { ownerId, listId ->
                            navController.navigate(Routes.favourites(ownerId, listId))
                        },
                        onRequireAuth = openAuth,
                        onExplore = { navigateTab(Routes.EXPLORE) },
                    )
                }

                composable(Routes.AUTH) {
                    AuthScreen(
                        repository = repository,
                        onAuthenticated = { navController.popBackStack() },
                        onBack = { navController.popBackStack() },
                        onContinueAsVisitor = { navController.popBackStack() },
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onRequireAuth = openAuth,
                        onLoggedOut = {
                            navController.navigate(Routes.EXPLORE) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    inclusive = false
                                }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable(Routes.NOTIFICATIONS) {
                    NotificationsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onRequireAuth = openAuth,
                    )
                }

                composable(Routes.CREATE_TRAIL) {
                    CreateTrailScreen(
                        repository = repository,
                        imageStore = container.imageStore,
                        locationTracker = container.locationTracker,
                        routeRecording = container.routeRecording,
                        onBack = { navController.popBackStack() },
                        onCreated = { trailId ->
                            navController.navigate(Routes.trail(trailId)) {
                                popUpTo(Routes.CREATE_TRAIL) { inclusive = true }
                            }
                        },
                        onRequireAuth = openAuth,
                    )
                }

                composable(
                    route = Routes.CREATE_POST,
                    arguments = listOf(
                        navArgument("trailId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    CreatePostScreen(
                        repository = repository,
                        imageStore = container.imageStore,
                        initialTrailId = entry.arguments?.getString("trailId"),
                        onBack = { navController.popBackStack() },
                        onPublished = { postId ->
                            navController.navigate(Routes.post(postId)) {
                                popUpTo(Routes.CREATE_POST) { inclusive = true }
                            }
                        },
                        onRequireAuth = openAuth,
                    )
                }

                composable(
                    route = "trail/{trailId}",
                    arguments = listOf(navArgument("trailId") { type = NavType.StringType }),
                ) { entry ->
                    TrailDetailScreen(
                        repository = repository,
                        trailId = entry.arguments?.getString("trailId").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenPerson = openPerson,
                        onOpenChat = { navController.navigate(Routes.chat(it)) },
                        onOpenCreatePost = { trailId ->
                            navController.navigate(Routes.createPost(trailId))
                        },
                        onOpenPost = openPost,
                        onRequireAuth = openAuth,
                    )
                }

                composable(
                    route = "post/{postId}",
                    arguments = listOf(navArgument("postId") { type = NavType.StringType }),
                ) { entry ->
                    PostDetailScreen(
                        repository = repository,
                        postId = entry.arguments?.getString("postId").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenPerson = openPerson,
                        onOpenTrail = openTrail,
                        onRequireAuth = openAuth,
                    )
                }

                composable(
                    route = "chat/{trailId}",
                    arguments = listOf(navArgument("trailId") { type = NavType.StringType }),
                ) { entry ->
                    ChatScreen(
                        repository = repository,
                        trailId = entry.arguments?.getString("trailId").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenTrail = openTrail,
                        onOpenPerson = openPerson,
                        onRequireAuth = openAuth,
                    )
                }

                composable(
                    route = "person/{userId}",
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) { entry ->
                    ProfileScreen(
                        repository = repository,
                        userId = entry.arguments?.getString("userId").orEmpty(),
                        unreadCount = unreadCount,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = openNotifications,
                        onOpenSettings = openSettings,
                        onOpenTrail = openTrail,
                        onOpenPost = openPost,
                        onOpenList = { ownerId, listId ->
                            navController.navigate(Routes.favourites(ownerId, listId))
                        },
                        onRequireAuth = openAuth,
                        onExplore = { navigateTab(Routes.EXPLORE) },
                    )
                }

                composable(
                    route = "favourites/{ownerId}/{listId}",
                    arguments = listOf(
                        navArgument("ownerId") { type = NavType.StringType },
                        navArgument("listId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    FavouritesScreen(
                        repository = repository,
                        ownerId = entry.arguments?.getString("ownerId").orEmpty(),
                        listId = entry.arguments?.getString("listId").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenTrail = openTrail,
                        onExplore = { navigateTab(Routes.EXPLORE) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.TabItem(
    route: String,
    currentRoute: String?,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = currentRoute == route,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label) },
    )
}
