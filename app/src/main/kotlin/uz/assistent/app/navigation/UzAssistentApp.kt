package uz.assistent.app.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import uz.assistent.core.R as CoreR
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.SearchMode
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
    HOME("home", CoreR.string.nav_home, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    DISCOVER("discover", CoreR.string.nav_discover, Icons.Filled.Explore, Icons.Outlined.Explore),
    LIBRARY("library", CoreR.string.nav_library, Icons.Filled.Bookmark, Icons.Outlined.Bookmark),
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
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showNav = TopDestination.entries.any { it.route == currentRoute }

    LaunchedEffect(sharedRequest?.id) {
        val req = sharedRequest ?: return@LaunchedEffect
        if (req.openVoice) {
            navController.navigate(Routes.VOICE_CALL)
        } else {
            navController.navigate(Routes.chat(query = req.query, mode = SearchMode.QUICK))
        }
        onSharedConsumed()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val wide = maxWidth >= 600.dp
        Row(Modifier.fillMaxSize()) {
            if (wide && showNav) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    TopDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navController.goTop(dest.route) },
                            icon = { Icon(if (selected) dest.selectedIcon else dest.unselectedIcon, contentDescription = null) },
                            label = { Text(stringResource(dest.label)) },
                        )
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = TopDestination.HOME.route,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = { fadeIn(animationSpec = tween(220)) },
                    exitTransition = { fadeOut(animationSpec = tween(180)) },
                ) {
                    composable(TopDestination.HOME.route) {
                        HomeScreen(
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                            onOpenVoiceCall = { navController.navigate(Routes.VOICE_CALL) },
                            onSubmit = { q, m -> navController.navigate(Routes.chat(query = q, mode = m)) },
                        )
                    }
                    composable(TopDestination.DISCOVER.route) {
                        DiscoverScreen(
                            onRunWorkflow = { q, m, f ->
                                navController.navigate(Routes.chat(query = q, mode = m, focus = f))
                            },
                        )
                    }
                    composable(TopDestination.LIBRARY.route) {
                        LibraryScreen(onOpen = { id -> navController.navigate(Routes.chat(id = id)) })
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
                            onOpenSpace = { space ->
                                navController.navigate(Routes.chat(spaceId = space.id))
                            },
                        )
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(onBack = { navController.popBackStack() })
                    }
                }

                if (!wide && showNav) {
                    FloatingNavDock(
                        currentRoute = currentRoute,
                        onSelect = { navController.goTop(it) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavDock(
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        shadowElevation = 16.dp,
        tonalElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopDestination.entries.forEach { dest ->
                val selected = currentRoute == dest.route
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.04f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = 0.75f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "dock_scale_${dest.route}",
                )
                Surface(
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    modifier = Modifier
                        .scale(scale)
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(CircleShape)
                        .testTag("nav_tab_${dest.route}")
                        .clickable { onSelect(dest.route) },
                ) {
                    Row(
                        Modifier.padding(horizontal = if (selected) 16.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = stringResource(dest.label),
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        AnimatedVisibility(visible = selected) {
                            Row {
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    stringResource(dest.label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun NavController.goTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
