package uz.assistent.app.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import java.util.Locale
import kotlinx.coroutines.launch
import uz.assistent.app.auth.AuthGateScreen
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.components.GradientPrimaryButton
import uz.assistent.core.ui.components.UserInitialsAvatar
import uz.assistent.core.ui.components.UzStarLogo
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.core.ui.theme.UzAccents
import uz.assistent.domain.auth.AuthSessionState
import uz.assistent.domain.auth.UserAccount
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.feature.chat.ChatScreen
import uz.assistent.feature.chat.VoiceCallScreen
import uz.assistent.feature.discover.DiscoverScreen
import uz.assistent.feature.home.HomeScreen
import uz.assistent.feature.library.LibraryScreen
import uz.assistent.feature.settings.AgentsScreen
import uz.assistent.feature.settings.ConnectedAppsScreen
import uz.assistent.feature.settings.ConnectedAppsViewModel
import uz.assistent.feature.settings.ConnectorsScreen
import uz.assistent.feature.settings.DeviceFilesScreen
import uz.assistent.feature.settings.RemindersScreen
import uz.assistent.feature.settings.SettingsScreen
import uz.assistent.feature.settings.SettingsViewModel
import uz.assistent.feature.spaces.SpacesScreen

enum class TopDestination(
    val route: String,
    @StringRes val label: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", CoreR.string.nav_home, Icons.Outlined.AutoAwesome, Icons.Outlined.AutoAwesome),
    DISCOVER("discover", CoreR.string.nav_discover, Icons.Filled.Explore, Icons.Outlined.Explore),
    LIBRARY("library", CoreR.string.nav_library, Icons.Outlined.Bookmark, Icons.Outlined.Bookmark),
    SPACES("spaces", CoreR.string.nav_spaces, Icons.Filled.Layers, Icons.Outlined.Layers),
}

object Routes {
    const val SETTINGS = "settings"
    const val REMINDERS = "reminders"
    const val CONNECTORS = "connectors"
    const val DEVICE_FILES = "device_files"
    const val APPS = "connected_apps"
    const val AGENTS = "agents"
    const val VOICE_CALL = "voice_call"
    const val CHAT = "chat?id={id}&q={q}&mode={mode}&spaceId={spaceId}&focus={focus}"

    fun chat(
        id: Long = -1L,
        query: String? = null,
        mode: SearchMode = SearchMode.QUICK,
        spaceId: Long = -1L,
        focus: Focus = Focus.ALL,
    ): String = "chat?id=$id" +
        (query?.let { "&q=${Uri.encode(it)}" } ?: "") +
        "&mode=${mode.name}&spaceId=$spaceId&focus=${focus.name}"
}

data class SharedLaunchRequest(
    val id: String,
    val query: String? = null,
    val openVoice: Boolean = false,
    val autoStartListening: Boolean = false,
)

@Composable
fun UzAssistentApp(
    sharedRequest: SharedLaunchRequest? = null,
    onSharedConsumed: () -> Unit = {},
    shellViewModel: AppShellViewModel = hiltViewModel(),
) {
    val currentUser by shellViewModel.currentUser.collectAsStateWithLifecycle()
    val recentChats by shellViewModel.recentConversations.collectAsStateWithLifecycle()
    val tokenUsage by shellViewModel.tokenUsage.collectAsStateWithLifecycle()
    val providerLabel by shellViewModel.activeProviderLabel.collectAsStateWithLifecycle()
    val activeUser = currentUser ?: UserAccount(
        id = 0L,
        name = "Komilov Temurbek",
        email = "",
    )
    var autoStartVoiceFromWakeWord by remember { mutableStateOf(false) }

                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val showDrawer = TopDestination.entries.any { it.route == currentRoute }
                val drawerState = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()

                LaunchedEffect(currentRoute) {
                    shellViewModel.onVoiceCallVisibilityChanged(currentRoute == Routes.VOICE_CALL)
                }

    LaunchedEffect(sharedRequest?.id) {
        val req = sharedRequest ?: return@LaunchedEffect
        if (req.openVoice) {
            if (req.autoStartListening) {
                autoStartVoiceFromWakeWord = true
            }
            if (currentRoute != Routes.VOICE_CALL) {
                navController.navigate(Routes.VOICE_CALL) {
                    launchSingleTop = true
                }
            }
        } else {
            navController.navigate(Routes.chat(query = req.query, mode = SearchMode.QUICK))
        }
        onSharedConsumed()
    }

    val openDrawer: () -> Unit = {
        scope.launch { drawerState.open() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = showDrawer,
        drawerContent = {
            AppDrawerSheet(
                currentRoute = currentRoute,
                currentUser = activeUser,
                recentChats = recentChats,
                tokenUsage = tokenUsage,
                providerLabel = providerLabel,
                onNewChat = {
                    scope.launch { drawerState.close() }
                    navController.goTop(TopDestination.HOME.route)
                },
                onNavigateTop = { route ->
                    scope.launch { drawerState.close() }
                    navController.goTop(route)
                },
                onOpenVoiceCall = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.VOICE_CALL)
                },
                onOpenConnectedApps = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.APPS)
                },
                onOpenAgents = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.AGENTS)
                },
                onOpenConnectors = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.CONNECTORS)
                },
                onOpenDeviceFiles = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.DEVICE_FILES)
                },
                onOpenReminders = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.REMINDERS)
                },
                onOpenChat = { id ->
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.chat(id = id))
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.SETTINGS)
                },
                onRenameChat = { id, title -> shellViewModel.renameConversation(id, title) },
                onDeleteChat = { id -> shellViewModel.deleteConversation(id) },
                onTogglePinChat = { id, pinned -> shellViewModel.setConversationPinned(id, pinned) },
            )
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            NavHost(
                navController = navController,
                startDestination = TopDestination.HOME.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(animationSpec = tween(200)) },
                exitTransition = { fadeOut(animationSpec = tween(160)) },
            ) {
                composable(TopDestination.HOME.route) {
                    TopLevelScaffold(currentRoute, { route -> navController.goTop(route) }) {
                    HomeScreen(
                        onOpenMenu = openDrawer,
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenVoiceCall = { navController.navigate(Routes.VOICE_CALL) },
                        onSubmit = { q, m -> navController.navigate(Routes.chat(query = q, mode = m)) },
                        onMicActiveChanged = shellViewModel::onInlineMicActiveChanged,
                        currentUserInitials = activeUser.initials,
                        currentUserAvatarPath = activeUser.avatarPath,
                        onOpenProfile = { navController.navigate(Routes.SETTINGS) },
                    )
                    }
                }
                composable(TopDestination.DISCOVER.route) {
                    TopLevelScaffold(currentRoute, { route -> navController.goTop(route) }) {
                    DiscoverScreen(
                        onOpenMenu = openDrawer,
                        onRunWorkflow = { q, m, f ->
                            navController.navigate(Routes.chat(query = q, mode = m, focus = f))
                        },
                    )
                    }
                }
                composable(TopDestination.LIBRARY.route) {
                    TopLevelScaffold(currentRoute, { route -> navController.goTop(route) }) {
                    LibraryScreen(
                        onOpenMenu = openDrawer,
                        onOpen = { id -> navController.navigate(Routes.chat(id = id)) },
                    )
                    }
                }
                composable(
                    route = Routes.CHAT,
                    arguments = listOf(
                        navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("q") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("mode") { type = NavType.StringType; defaultValue = "QUICK" },
                        navArgument("spaceId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("focus") { type = NavType.StringType; defaultValue = "ALL" },
                    ),
                ) {
                    ChatScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenVoiceCall = { navController.navigate(Routes.VOICE_CALL) },
                        onMicActiveChanged = shellViewModel::onInlineMicActiveChanged,
                    )
                }
                composable(Routes.VOICE_CALL) {
                    VoiceCallScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        autoStartListening = autoStartVoiceFromWakeWord,
                        onAutoStartConsumed = { autoStartVoiceFromWakeWord = false },
                    )
                }
                composable(TopDestination.SPACES.route) {
                    TopLevelScaffold(currentRoute, { route -> navController.goTop(route) }) {
                    SpacesScreen(
                        onOpenMenu = openDrawer,
                        onOpenSpace = { space ->
                            navController.navigate(Routes.chat(spaceId = space.id))
                        },
                    )
                    }
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenConnectedApps = { navController.navigate(Routes.APPS) },
                        currentUser = activeUser,
                        onUpdateProfile = { newName, newAvatarPath ->
                            shellViewModel.updateProfile(newName, newAvatarPath)
                        },
                    )
                }
                composable(Routes.REMINDERS) {
                    RemindersScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.CONNECTORS) {
                    ConnectorsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.DEVICE_FILES) {
                    DeviceFilesScreen(
                        onBack = { navController.popBackStack() },
                        onRunWithAi = { prompt ->
                            navController.navigate(Routes.chat(query = prompt, mode = SearchMode.QUICK))
                        },
                    )
                }
                composable(Routes.APPS) {
                    ConnectedAppsScreen(
                        onBack = { navController.popBackStack() },
                        onRunWithAi = { prompt ->
                            navController.navigate(Routes.chat(query = prompt, mode = SearchMode.QUICK))
                        },
                    )
                }
                composable(Routes.AGENTS) {
                    val settingsViewModel: SettingsViewModel = hiltViewModel()
                    val isScreenAgentEnabled by settingsViewModel.isScreenAgentEnabled.collectAsStateWithLifecycle()
                    val connectedAppsVm: ConnectedAppsViewModel = hiltViewModel()
                    val connectedState by connectedAppsVm.uiState.collectAsStateWithLifecycle()
                    val appContext = androidx.compose.ui.platform.LocalContext.current
                    val deviceFilesCount = remember {
                        uz.assistent.core.ui.DeviceWorkspaceStore.all(appContext).size
                    }
                    AgentsScreen(
                        isScreenAgentEnabled = isScreenAgentEnabled,
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenConnectedApps = { navController.navigate(Routes.APPS) },
                        onOpenVoiceCall = { navController.navigate(Routes.VOICE_CALL) },
                        onOpenMenu = openDrawer,
                        onOpenConnectors = { navController.navigate(Routes.CONNECTORS) },
                        onOpenDeviceFiles = { navController.navigate(Routes.DEVICE_FILES) },
                        connectedAppsCount = connectedState.connectedCount,
                        deviceFilesCount = deviceFilesCount,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppDrawerSheet(
    currentRoute: String?,
    currentUser: UserAccount,
    recentChats: List<Conversation>,
    tokenUsage: TokenUsageStats,
    providerLabel: String,
    onNewChat: () -> Unit,
    onNavigateTop: (String) -> Unit,
    onOpenVoiceCall: () -> Unit,
    onOpenConnectedApps: () -> Unit,
    onOpenAgents: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenConnectors: () -> Unit,
    onOpenDeviceFiles: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onRenameChat: (Long, String) -> Unit,
    onDeleteChat: (Long) -> Unit,
    onTogglePinChat: (Long, Boolean) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var renamingChat by remember { mutableStateOf<Conversation?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingChat by remember { mutableStateOf<Conversation?>(null) }
    val filteredChats = remember(recentChats, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) recentChats
        else recentChats.filter { it.title.contains(q, ignoreCase = true) }
    }

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.background,
        drawerContentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.widthIn(max = 320.dp),
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            // Header: logo + name only
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                UzStarLogo(size = 34.dp)
                Text(
                    stringResource(CoreR.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(12.dp))

            // New chat: single rounded button
            val newChatShape = RoundedCornerShape(24.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(newChatShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, newChatShape)
                    .clickable(onClick = onNewChat)
                    .testTag("drawer_new_chat_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(CoreR.string.drawer_new_chat),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(Modifier.height(10.dp))

            DrawerGroupLabel(stringResource(CoreR.string.drawer_group_main))
            DrawerNavItem(
                icon = Icons.Outlined.AutoAwesome,
                label = stringResource(CoreR.string.drawer_room_agents),
                selected = currentRoute == Routes.AGENTS,
                onClick = onOpenAgents,
                modifier = Modifier.testTag("drawer_room_agents_button"),
            )
            DrawerNavItem(
                icon = Icons.Outlined.ChatBubbleOutline,
                label = stringResource(CoreR.string.drawer_chats),
                selected = currentRoute == TopDestination.LIBRARY.route,
                onClick = { onNavigateTop(TopDestination.LIBRARY.route) },
                modifier = Modifier.testTag("nav_tab_library"),
            )

            DrawerGroupLabel(stringResource(CoreR.string.drawer_group_voice))
            DrawerNavItem(
                icon = Icons.Outlined.GraphicEq,
                label = stringResource(CoreR.string.drawer_live_voice),
                selected = false,
                onClick = onOpenVoiceCall,
                modifier = Modifier.testTag("drawer_voice_button"),
            )

            DrawerGroupLabel(stringResource(CoreR.string.drawer_group_other))
            DrawerNavItem(
                icon = Icons.Outlined.Layers,
                label = stringResource(CoreR.string.nav_spaces),
                selected = currentRoute == TopDestination.SPACES.route,
                onClick = { onNavigateTop(TopDestination.SPACES.route) },
                modifier = Modifier.testTag("nav_tab_spaces"),
            )
            DrawerNavItem(
                icon = Icons.Default.Settings,
                label = stringResource(CoreR.string.drawer_connectors),
                selected = currentRoute == Routes.CONNECTORS,
                onClick = onOpenConnectors,
                modifier = Modifier.testTag("drawer_connectors_button"),
            )
            DrawerNavItem(
                icon = Icons.Default.AttachFile,
                label = stringResource(CoreR.string.drawer_device_files),
                selected = currentRoute == Routes.DEVICE_FILES,
                onClick = onOpenDeviceFiles,
                modifier = Modifier.testTag("drawer_device_files_button"),
            )
            DrawerNavItem(
                icon = Icons.Default.NotificationsActive,
                label = stringResource(CoreR.string.drawer_reminders),
                selected = currentRoute == Routes.REMINDERS,
                onClick = onOpenReminders,
                modifier = Modifier.testTag("drawer_reminders_button"),
            )
            DrawerNavItem(
                icon = Icons.Default.Key,
                label = stringResource(CoreR.string.drawer_settings),
                selected = currentRoute == Routes.SETTINGS,
                onClick = onOpenSettings,
                modifier = Modifier.testTag("drawer_api_tokens_button"),
            )

            HorizontalDivider(
                Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(CoreR.string.drawer_recent_chats),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(CoreR.string.drawer_view_all),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onNavigateTop(TopDestination.LIBRARY.route) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }

            Spacer(Modifier.height(6.dp))

            // Chat search
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                stringResource(CoreR.string.drawer_search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_search_input"),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(CoreR.string.cancel),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .clickable { searchQuery = "" },
                        )
                    }
                }
            }

            val now = System.currentTimeMillis()
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp),
            ) {
                if (filteredChats.isEmpty()) {
                    item {
                        Text(
                            stringResource(
                                if (searchQuery.isBlank()) CoreR.string.drawer_no_chats else CoreR.string.drawer_no_search_results,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        )
                    }
                } else {
                    items(filteredChats, key = { it.id }) { conv ->
                        var menuOpen by remember(conv.id) { mutableStateOf(false) }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenChat(conv.id) }
                                .padding(start = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    conv.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    relativeChatTime(conv.updatedAt, now),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.testTag("drawer_chat_menu_${conv.id}"),
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = stringResource(CoreR.string.drawer_chat_actions),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (conv.pinned) CoreR.string.unpin else CoreR.string.pin,
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.PushPin,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onTogglePinChat(conv.id, !conv.pinned)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(CoreR.string.rename)) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            renameText = conv.title
                                            renamingChat = conv
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(CoreR.string.delete),
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            deletingChat = conv
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Compact profile card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    UserInitialsAvatar(
                        initials = currentUser.initials,
                        size = 38.dp,
                        avatarPath = currentUser.avatarPath,
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenSettings),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            currentUser.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(
                                CoreR.string.token_pill_label,
                                formatCompactDrawerTokens(tokenUsage.totalTokens),
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (tokenUsage.isBudgetExceeded) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("drawer_settings_button"),
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = stringResource(CoreR.string.settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    renamingChat?.let { conv ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { renamingChat = null },
            title = { Text(stringResource(CoreR.string.drawer_rename_chat_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("drawer_rename_input"),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = renameText.trim()
                        if (clean.isNotEmpty()) {
                            onRenameChat(conv.id, clean)
                        }
                        renamingChat = null
                    },
                    enabled = renameText.isNotBlank(),
                ) {
                    Text(stringResource(CoreR.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingChat = null }) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }

    deletingChat?.let { conv ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { deletingChat = null },
            title = { Text(stringResource(CoreR.string.drawer_delete_chat_title)) },
            text = { Text(stringResource(CoreR.string.drawer_delete_chat_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteChat(conv.id)
                        deletingChat = null
                    },
                ) {
                    Text(
                        stringResource(CoreR.string.delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingChat = null }) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DrawerGroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun DrawerNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun relativeChatTime(updatedAt: Long, now: Long): String {
    val diff = (now - updatedAt).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = diff / 3_600_000L
    val days = diff / 86_400_000L
    return when {
        minutes < 1L -> stringResource(CoreR.string.time_just_now)
        minutes < 60L -> stringResource(CoreR.string.time_minutes_ago, minutes.toInt())
        hours < 24L -> stringResource(CoreR.string.time_hours_ago, hours.toInt())
        days < 2L -> stringResource(CoreR.string.time_yesterday)
        days < 7L -> stringResource(CoreR.string.time_days_ago, days.toInt())
        else -> SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(updatedAt))
    }
}

@Composable
private fun TopLevelScaffold(
    currentRoute: String?,
    onSelectRoute: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .consumeWindowInsets(WindowInsets.navigationBars),
        ) {
            content()
        }
        AppBottomBar(currentRoute = currentRoute, onSelectRoute = onSelectRoute)
    }
}

@Composable
private fun AppBottomBar(
    currentRoute: String?,
    onSelectRoute: (String) -> Unit,
) {
    val tabs = listOf(
        Triple(TopDestination.HOME.route, CoreR.string.tab_room, Icons.Outlined.AutoAwesome),
        Triple(TopDestination.LIBRARY.route, CoreR.string.tab_chats, Icons.Outlined.ChatBubbleOutline),
    )
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tabs.forEach { (route, labelRes, icon) ->
                val selected = currentRoute == route
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectRoute(route) }
                        .padding(vertical = 6.dp)
                        .testTag("bottom_tab_$route"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        Modifier
                            .size(width = 46.dp, height = 26.dp)
                            .clip(CircleShape)
                            .background(if (selected) UzAccents.Violet.copy(alpha = 0.18f) else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        stringResource(labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun formatCompactDrawerTokens(tokens: Long): String = when {
    tokens >= 1_000_000L -> String.format(Locale.US, "%.1fM", tokens / 1_000_000f)
    tokens >= 1_000L -> String.format(Locale.US, "%.1fK", tokens / 1_000f)
    else -> tokens.toString()
}

private fun NavController.goTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
