package uz.assistent.app.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import android.widget.Toast
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import java.util.Locale
import kotlinx.coroutines.launch
import uz.assistent.app.auth.attemptAutoSignIn
import uz.assistent.app.auth.onGoogleSignInClicked
import uz.assistent.app.auth.signOutGoogleAccount
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.domain.ai.CloudAccountState
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.feature.chat.ChatScreen
import uz.assistent.feature.chat.VoiceCallScreen
import uz.assistent.feature.discover.DiscoverScreen
import uz.assistent.feature.home.HomeScreen
import uz.assistent.feature.library.LibraryScreen
import uz.assistent.feature.settings.SettingsScreen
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
)

@Composable
fun UzAssistentApp(
    sharedRequest: SharedLaunchRequest? = null,
    onSharedConsumed: () -> Unit = {},
    shellViewModel: AppShellViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showDrawer = TopDestination.entries.any { it.route == currentRoute }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isGoogleSigningIn by remember { mutableStateOf(false) }

    val recentChats by shellViewModel.recentConversations.collectAsStateWithLifecycle()
    val tokenUsage by shellViewModel.tokenUsage.collectAsStateWithLifecycle()
    val providerLabel by shellViewModel.activeProviderLabel.collectAsStateWithLifecycle()
    val cloudAccount by shellViewModel.cloudAccount.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
        )
    }

    val triggerGoogleSignIn: () -> Unit = {
        if (!isGoogleSigningIn) {
            isGoogleSigningIn = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    isGoogleSigningIn = false
                    shellViewModel.syncCloudNow()
                },
                onAuthCancelled = { isGoogleSigningIn = false },
                onAuthError = { msg ->
                    isGoogleSigningIn = false
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    val triggerGoogleSignOut: () -> Unit = {
        signOutGoogleAccount(
            credentialManager = credentialManager,
            scope = scope,
        )
    }

    LaunchedEffect(sharedRequest?.id) {
        val req = sharedRequest ?: return@LaunchedEffect
        if (req.openVoice) {
            navController.navigate(Routes.VOICE_CALL)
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
                recentChats = recentChats,
                tokenUsage = tokenUsage,
                providerLabel = providerLabel,
                cloudAccount = cloudAccount,
                isGoogleSigningIn = isGoogleSigningIn,
                onGoogleSignIn = triggerGoogleSignIn,
                onSyncCloudNow = shellViewModel::syncCloudNow,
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
                onOpenChat = { id ->
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.chat(id = id))
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Routes.SETTINGS)
                },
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
                    HomeScreen(
                        onOpenMenu = openDrawer,
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenVoiceCall = { navController.navigate(Routes.VOICE_CALL) },
                        onSubmit = { q, m -> navController.navigate(Routes.chat(query = q, mode = m)) },
                        cloudAccount = cloudAccount,
                        isGoogleSigningIn = isGoogleSigningIn,
                        onGoogleSignIn = triggerGoogleSignIn,
                    )
                }
                composable(TopDestination.DISCOVER.route) {
                    DiscoverScreen(
                        onOpenMenu = openDrawer,
                        onRunWorkflow = { q, m, f ->
                            navController.navigate(Routes.chat(query = q, mode = m, focus = f))
                        },
                    )
                }
                composable(TopDestination.LIBRARY.route) {
                    LibraryScreen(
                        onOpenMenu = openDrawer,
                        onOpen = { id -> navController.navigate(Routes.chat(id = id)) },
                    )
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
                    )
                }
                composable(Routes.VOICE_CALL) {
                    VoiceCallScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    )
                }
                composable(TopDestination.SPACES.route) {
                    SpacesScreen(
                        onOpenMenu = openDrawer,
                        onOpenSpace = { space ->
                            navController.navigate(Routes.chat(spaceId = space.id))
                        },
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onGoogleSignIn = triggerGoogleSignIn,
                        onGoogleSignOut = triggerGoogleSignOut,
                        isGoogleSigningIn = isGoogleSigningIn,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppDrawerSheet(
    currentRoute: String?,
    recentChats: List<Conversation>,
    tokenUsage: TokenUsageStats,
    providerLabel: String,
    cloudAccount: CloudAccountState,
    isGoogleSigningIn: Boolean,
    onGoogleSignIn: () -> Unit,
    onSyncCloudNow: () -> Unit,
    onNewChat: () -> Unit,
    onNavigateTop: (String) -> Unit,
    onOpenVoiceCall: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.background,
        drawerContentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.widthIn(max = 310.dp),
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            // Brand + New Chat Pill
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(CoreR.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (providerLabel.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            providerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNewChat)
                    .testTag("drawer_new_chat_button"),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(CoreR.string.drawer_new_chat),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            val navColors = NavigationDrawerItemDefaults.colors(
                selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unselectedContainerColor = MaterialTheme.colorScheme.background,
                selectedIconColor = MaterialTheme.colorScheme.onBackground,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                unselectedTextColor = MaterialTheme.colorScheme.onSurface,
            )

            NavigationDrawerItem(
                selected = currentRoute == TopDestination.DISCOVER.route,
                onClick = { onNavigateTop(TopDestination.DISCOVER.route) },
                icon = { Icon(Icons.Default.Explore, contentDescription = null) },
                label = { Text(stringResource(CoreR.string.nav_discover)) },
                colors = navColors,
                modifier = Modifier.testTag("nav_tab_discover"),
            )
            NavigationDrawerItem(
                selected = currentRoute == TopDestination.SPACES.route,
                onClick = { onNavigateTop(TopDestination.SPACES.route) },
                icon = { Icon(Icons.Default.Layers, contentDescription = null) },
                label = { Text(stringResource(CoreR.string.nav_spaces)) },
                colors = navColors,
                modifier = Modifier.testTag("nav_tab_spaces"),
            )
            NavigationDrawerItem(
                selected = false,
                onClick = onOpenVoiceCall,
                icon = { Icon(Icons.Default.GraphicEq, contentDescription = null) },
                label = { Text(stringResource(CoreR.string.voice_call_button)) },
                colors = navColors,
                modifier = Modifier.testTag("drawer_voice_button"),
            )
            NavigationDrawerItem(
                selected = currentRoute == TopDestination.LIBRARY.route,
                onClick = { onNavigateTop(TopDestination.LIBRARY.route) },
                icon = { Icon(Icons.Default.History, contentDescription = null) },
                label = { Text(stringResource(CoreR.string.drawer_all_chats)) },
                colors = navColors,
                modifier = Modifier.testTag("nav_tab_library"),
            )

            HorizontalDivider(
                Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Text(
                stringResource(CoreR.string.drawer_recent_chats),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )

            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (recentChats.isEmpty()) {
                    item {
                        Text(
                            stringResource(CoreR.string.drawer_no_chats),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    items(recentChats, key = { it.id }) { conv ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenChat(conv.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Default.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                conv.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Google Account & Sync Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        if (!cloudAccount.isSignedIn) onGoogleSignIn() else onSyncCloudNow()
                    }
                    .testTag("drawer_google_account_card"),
            ) {
                if (!cloudAccount.isSignedIn) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (isGoogleSigningIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            stringResource(CoreR.string.google_sign_in_btn),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    key(cloudAccount.uid) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                if (cloudAccount.isSyncing) Icons.Default.Sync else Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    cloudAccount.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    stringResource(
                                        CoreR.string.google_synced_counts,
                                        cloudAccount.syncedMemoriesCount,
                                        cloudAccount.syncedSpacesCount,
                                        cloudAccount.syncedChatsCount,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Bottom Token Summary + Settings Entry
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenSettings)
                    .testTag("drawer_settings_button"),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(CoreR.string.drawer_api_settings),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Default.DataUsage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp),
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
                            )
                        }
                    }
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
