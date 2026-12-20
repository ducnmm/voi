package com.voi.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.SportsTennis
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.voi.app.core.i18n.LocalVoiStrings
import com.voi.app.core.model.ChatRoom
import com.voi.app.core.model.SessionDto
import com.voi.app.core.theme.LocalVoiColors
import com.voi.app.ui.AppViewModel
import com.voi.app.ui.screens.*

private object VoiRoute {
    const val SESSIONS = "tab_sessions"
    const val MESSAGES = "tab_messages"
    const val ALERTS = "tab_alerts"
    const val PROFILE = "tab_profile"

    const val SESSION_DETAIL = "session/{id}"
    const val COMMUNITY_DETAIL = "community/{id}"
    const val CREATE_SESSION = "create_session"
    const val EDIT_SESSION = "edit_session"
    const val DUPLICATE_SESSION = "duplicate_session"
    const val LINEUP = "lineup/{id}"
    const val MAP = "map"
    const val CHAT = "chat/{kind}/{id}/{title}"
    const val PEOPLE = "people/{hosts}"
    const val PERSON_DETAIL = "person/{id}"
    const val MANAGE_EVENTS = "manage_events"
    const val SETTINGS = "settings"
    const val BLOCKED_USERS = "blocked_users"
    const val LEGAL = "legal/{privacy}"

    fun session(id: String) = "session/$id"
    fun community(id: String) = "community/$id"
    fun lineup(id: String) = "lineup/$id"
    fun people(hosts: Boolean) = "people/$hosts"
    fun person(id: String) = "person/$id"
    fun legal(privacy: Boolean) = "legal/$privacy"
    fun chat(room: ChatRoom): String {
        val (kind, id) = when (room) {
            is ChatRoom.Session -> "session" to room.sessionId
            is ChatRoom.Group -> "group" to room.groupId
        }
        return "chat/$kind/$id/${Uri.encode(room.title)}"
    }
}

private data class TabItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val badgeCount: Int = 0
)

@Composable
fun VoiRoot(appViewModel: AppViewModel) {
    val state by appViewModel.uiState.collectAsState()
    val colors = LocalVoiColors.current

    if (!state.bootstrapped) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.court)
        }
        return
    }

    if (!state.prefs.didOnboard) {
        OnboardingScreen(onComplete = { appViewModel.completeOnboarding() })
        return
    }

    val showMainApp = state.isAuthenticated || state.guestMode
    val navController = rememberNavController()
    var sessionForForm by remember { mutableStateOf<SessionDto?>(null) }

    if (!showMainApp) {
        LoginScreen(
            appViewModel = appViewModel,
            onBrowseGuest = { appViewModel.enterGuestMode() }
        )
    } else {
        val s = LocalVoiStrings.current
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        val tabs = listOf(
            TabItem(VoiRoute.SESSIONS, s.tabSessions, Icons.Outlined.SportsTennis, Icons.Rounded.SportsTennis),
            TabItem(VoiRoute.MESSAGES, s.tabMessages, Icons.Outlined.ChatBubbleOutline, Icons.Rounded.ChatBubble, state.unreadChatCount),
            TabItem(VoiRoute.ALERTS, s.tabAlerts, Icons.Outlined.Notifications, Icons.Rounded.Notifications, state.alertsUnread),
            TabItem(VoiRoute.PROFILE, s.tabProfile, Icons.Outlined.PersonOutline, Icons.Rounded.Person)
        )
        val tabRoutes = remember { setOf(VoiRoute.SESSIONS, VoiRoute.MESSAGES, VoiRoute.ALERTS, VoiRoute.PROFILE) }

        LaunchedEffect(state.openCreateSession) {
            if (state.openCreateSession && state.isAuthenticated) {
                appViewModel.consumeCreateSession()
                sessionForForm = null
                navController.navigate(VoiRoute.CREATE_SESSION)
            }
        }

        Scaffold(
            containerColor = colors.background,
            bottomBar = {
                if (currentRoute in tabRoutes) {
                    NavigationBar(containerColor = colors.surface) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (tab.badgeCount > 0) {
                                                Badge(containerColor = colors.destructive) {
                                                    Text(if (tab.badgeCount > 99) "99+" else tab.badgeCount.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.icon,
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.court,
                                    selectedTextColor = colors.court,
                                    unselectedIconColor = colors.muted,
                                    unselectedTextColor = colors.muted,
                                    indicatorColor = colors.court.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag("tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = VoiRoute.SESSIONS,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                composable(VoiRoute.SESSIONS) {
                    HomeScreen(
                        appViewModel = appViewModel,
                        onOpenSession = { navController.navigate(VoiRoute.session(it)) },
                        onOpenCommunity = { navController.navigate(VoiRoute.community(it)) },
                        onOpenCreate = {
                            sessionForForm = null
                            navController.navigate(VoiRoute.CREATE_SESSION)
                        },
                        onOpenMap = { navController.navigate(VoiRoute.MAP) },
                        onOpenPeople = { hosts -> navController.navigate(VoiRoute.people(hosts)) },
                        onRequestSignIn = { appViewModel.exitGuestModeToLogin() }
                    )
                }

                composable(VoiRoute.MESSAGES) {
                    MessagesScreen(
                        appViewModel = appViewModel,
                        onOpenRoom = { room -> navController.navigate(VoiRoute.chat(room)) },
                        onRequestSignIn = { appViewModel.exitGuestModeToLogin() }
                    )
                }

                composable(VoiRoute.ALERTS) {
                    NotificationsScreen(
                        appViewModel = appViewModel,
                        onOpenSession = { navController.navigate(VoiRoute.session(it)) },
                        onOpenInviteLookup = { appViewModel.openInviteLookup() },
                        onRequestSignIn = { appViewModel.exitGuestModeToLogin() }
                    )
                }

                composable(VoiRoute.PROFILE) {
                    ProfileScreen(
                        appViewModel = appViewModel,
                        onOpenSelfProfile = { navController.navigate(VoiRoute.person(it)) },
                        onOpenCreate = {
                            sessionForForm = null
                            navController.navigate(VoiRoute.CREATE_SESSION)
                        },
                        onOpenManageEvents = { navController.navigate(VoiRoute.MANAGE_EVENTS) },
                        onOpenSettings = { navController.navigate(VoiRoute.SETTINGS) },
                        onRequestSignIn = { appViewModel.exitGuestModeToLogin() }
                    )
                }

                composable(
                    route = VoiRoute.SESSION_DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    val id = entry.arguments?.getString("id").orEmpty()
                    SessionDetailScreen(
                        sessionId = id,
                        appViewModel = appViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenChat = { room -> navController.navigate(VoiRoute.chat(room)) },
                        onOpenLineup = { navController.navigate(VoiRoute.lineup(it.id)) },
                        onOpenEdit = {
                            sessionForForm = it
                            navController.navigate(VoiRoute.EDIT_SESSION)
                        },
                        onOpenDuplicate = {
                            sessionForForm = it
                            navController.navigate(VoiRoute.DUPLICATE_SESSION)
                        },
                        onOpenPerson = { navController.navigate(VoiRoute.person(it)) }
                    )
                }

                composable(
                    route = VoiRoute.COMMUNITY_DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    val id = entry.arguments?.getString("id").orEmpty()
                    CommunityDetailScreen(
                        listingId = id,
                        appViewModel = appViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VoiRoute.CREATE_SESSION) {
                    CreateSessionScreen(
                        appViewModel = appViewModel,
                        mode = SessionFormMode.CREATE,
                        onDone = { created ->
                            navController.popBackStack()
                            navController.navigate(VoiRoute.session(created.id))
                        },
                        onCancel = { navController.popBackStack() }
                    )
                }

                composable(VoiRoute.EDIT_SESSION) {
                    CreateSessionScreen(
                        appViewModel = appViewModel,
                        mode = SessionFormMode.EDIT,
                        sourceSession = sessionForForm,
                        onDone = { navController.popBackStack() },
                        onCancel = { navController.popBackStack() }
                    )
                }

                composable(VoiRoute.DUPLICATE_SESSION) {
                    CreateSessionScreen(
                        appViewModel = appViewModel,
                        mode = SessionFormMode.DUPLICATE,
                        sourceSession = sessionForForm,
                        onDone = { created ->
                            navController.popBackStack()
                            navController.navigate(VoiRoute.session(created.id))
                        },
                        onCancel = { navController.popBackStack() }
                    )
                }

                composable(
                    route = VoiRoute.LINEUP,
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    val id = entry.arguments?.getString("id").orEmpty()
                    LineupBoardScreen(
                        sessionId = id,
                        appViewModel = appViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VoiRoute.MAP) {
                    MapBrowseScreen(
                        appViewModel = appViewModel,
                        onOpenSession = { navController.navigate(VoiRoute.session(it)) },
                        onOpenCommunity = { navController.navigate(VoiRoute.community(it)) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = VoiRoute.CHAT,
                    arguments = listOf(
                        navArgument("kind") { type = NavType.StringType },
                        navArgument("id") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType }
                    )
                ) { entry ->
                    val kind = entry.arguments?.getString("kind").orEmpty()
                    val id = entry.arguments?.getString("id").orEmpty()
                    val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
                    val room = if (kind == "group") ChatRoom.Group(id, title) else ChatRoom.Session(id, title)
                    ChatScreen(
                        room = room,
                        appViewModel = appViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = VoiRoute.PEOPLE,
                    arguments = listOf(navArgument("hosts") { type = NavType.BoolType })
                ) { entry ->
                    val hosts = entry.arguments?.getBoolean("hosts") ?: true
                    PeopleScreen(
                        initialHosts = hosts,
                        appViewModel = appViewModel,
                        onOpenPerson = { navController.navigate(VoiRoute.person(it)) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = VoiRoute.PERSON_DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    val id = entry.arguments?.getString("id").orEmpty()
                    PersonDetailScreen(
                        userId = id,
                        appViewModel = appViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VoiRoute.MANAGE_EVENTS) {
                    ManageEventsScreen(
                        appViewModel = appViewModel,
                        onOpenSession = { navController.navigate(VoiRoute.session(it)) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VoiRoute.SETTINGS) {
                    SettingsScreen(
                        appViewModel = appViewModel,
                        onOpenBlockedUsers = { navController.navigate(VoiRoute.BLOCKED_USERS) },
                        onOpenLegal = { isPrivacy -> navController.navigate(VoiRoute.legal(isPrivacy)) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(VoiRoute.BLOCKED_USERS) {
                    BlockedUsersScreen(
                        appViewModel = appViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = VoiRoute.LEGAL,
                    arguments = listOf(navArgument("privacy") { type = NavType.BoolType })
                ) { entry ->
                    val isPrivacy = entry.arguments?.getBoolean("privacy") ?: true
                    LegalDocumentScreen(
                        isPrivacy = isPrivacy,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }

    // Global Invite Deep-Link & Lookup Sheet (accessible both logged out and logged in!)
    state.pendingInviteToken?.let { token ->
        InviteLookupSheet(
            initialToken = token,
            appViewModel = appViewModel,
            onDismiss = { appViewModel.dismissPendingInvite() },
            onJoinedSession = { sessionId ->
                appViewModel.dismissPendingInvite()
                if (showMainApp) navController.navigate(VoiRoute.session(sessionId))
            }
        )
    }
}
