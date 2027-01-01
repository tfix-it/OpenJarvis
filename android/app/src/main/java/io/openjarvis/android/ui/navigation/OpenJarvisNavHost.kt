package io.openjarvis.android.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.openjarvis.android.AppContainer
import io.openjarvis.android.ui.chat.ChatScreen
import io.openjarvis.android.ui.chat.ChatViewModel
import io.openjarvis.android.ui.operators.OperatorsScreen
import io.openjarvis.android.ui.operators.OperatorsViewModel
import io.openjarvis.android.ui.settings.SettingsScreen
import io.openjarvis.android.ui.settings.SettingsViewModel
import io.openjarvis.android.ui.telemetry.TelemetryScreen
import io.openjarvis.android.ui.telemetry.TelemetryViewModel
import io.openjarvis.android.ui.telemetry.TraceDetailScreen
import io.openjarvis.android.ui.theme.JarvisColors

enum class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    CHAT("chat", "Chat", Icons.Rounded.ChatBubbleOutline),
    OPERATORS("operators", "Operators", Icons.Rounded.SmartToy),
    TELEMETRY("telemetry", "Telemetry", Icons.Rounded.QueryStats),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings),
}

private const val ROUTE_TRACE_DETAIL = "trace_detail"

@Composable
fun OpenJarvisNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    // Shared ViewModels across tab switches so streaming chat & loaded telemetry stay warm
    val chatViewModel: ChatViewModel = viewModel(
        factory = ChatViewModel.Factory(
            repository = container.repository,
            historyRepository = container.chatHistoryRepository,
            ttsManager = container.ttsManager,
        ),
    )
    val operatorsViewModel: OperatorsViewModel = viewModel(
        factory = OperatorsViewModel.Factory(container.repository),
    )
    val telemetryViewModel: TelemetryViewModel = viewModel(
        factory = TelemetryViewModel.Factory(container.repository),
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(container.repository),
    )

    val navigateToTop: (TopDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = JarvisColors.Background,
        bottomBar = {
            if (currentRoute != ROUTE_TRACE_DETAIL) {
                androidx.compose.foundation.layout.Column {
                    HorizontalDivider(color = JarvisColors.Border)
                    NavigationBar(containerColor = JarvisColors.Surface) {
                        TopDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTop(dest) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = JarvisColors.Accent,
                                    selectedTextColor = JarvisColors.Accent,
                                    indicatorColor = JarvisColors.AccentDim,
                                    unselectedIconColor = JarvisColors.TextMuted,
                                    unselectedTextColor = JarvisColors.TextMuted,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopDestination.CHAT.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(TopDestination.CHAT.route) {
                ChatScreen(
                    viewModel = chatViewModel,
                    onOpenSettings = { navigateToTop(TopDestination.SETTINGS) },
                )
            }
            composable(TopDestination.OPERATORS.route) {
                OperatorsScreen(viewModel = operatorsViewModel)
            }
            composable(TopDestination.TELEMETRY.route) {
                TelemetryScreen(
                    viewModel = telemetryViewModel,
                    onTraceClick = { trace ->
                        telemetryViewModel.openTrace(trace)
                        navController.navigate(ROUTE_TRACE_DETAIL)
                    },
                )
            }
            composable(ROUTE_TRACE_DETAIL) {
                TraceDetailScreen(
                    viewModel = telemetryViewModel,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(TopDestination.SETTINGS.route) {
                SettingsScreen(viewModel = settingsViewModel)
            }
        }
    }
}
