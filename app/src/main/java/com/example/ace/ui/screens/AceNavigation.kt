package com.example.ace.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ace.core.UiState
import com.example.ace.core.signOut
import com.example.ace.data.model.EngineState
import com.example.ace.data.model.UserWorkspace
import com.example.ace.di.AceContainer
import com.example.ace.ui.state.AceViewModel
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryAmber
import kotlinx.serialization.Serializable

@Serializable
data class AceSectionRoute(val sectionName: String)

enum class AceSection(
    val number: String,
    val title: String,
    val shortTitle: String,
    val icon: ImageVector
) {
    HOME_DASHBOARD("01", "Home Dashboard", "Home", Icons.Rounded.Dashboard),
    AI_AGENTS("02", "AI Agents (13)", "Agents", Icons.Rounded.Psychology),
    RESEARCH_CENTRE("03", "Research Centre", "Research", Icons.Rounded.Search),
    CONTENT_CALENDAR("04", "Content Calendar", "Calendar", Icons.Rounded.CalendarMonth),
    SCRIPT_STUDIO("05", "Script Studio", "Scripts", Icons.Rounded.EditNote),
    VIDEO_PRODUCTION("06", "Video Production", "Produce", Icons.Rounded.Movie),
    PUBLISHED_CONTENT("07", "Published Content", "Published", Icons.Rounded.Publish),
    ANALYTICS("08", "Analytics", "Analytics", Icons.Rounded.AutoGraph),
    LEARNING_INTELLIGENCE("09", "Learning Intelligence", "Learning", Icons.Rounded.Psychology),
    INTEGRATIONS("10", "Integrations & Vault", "Vault", Icons.Rounded.Hub),
    API_USAGE("11", "API & Cost Usage", "Budget", Icons.Rounded.AccountBalanceWallet),
    AUTOMATION_SETTINGS("12", "Automation Settings", "Schedule", Icons.Rounded.Tune),
    NOTIFICATIONS("13", "Notifications", "Alerts", Icons.Rounded.Notifications),
    SECURITY_PRIVACY("14", "Security & Privacy", "Security", Icons.Rounded.Security)
}

@Composable
fun AceAppShell(
    currentUserId: String
) {
    val context = LocalContext.current
    val container = remember(context) { AceContainer.get(context.applicationContext) }
    val viewModel: AceViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer { AceViewModel(context.applicationContext, container, currentUserId) }
        }
    )

    val workspaceUi by viewModel.workspaceState.collectAsState()
    val statusMsg by viewModel.statusMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMsg) {
        val msg = statusMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    when (val state = workspaceUi) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text("Initializing ACE Studio...", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                AceSectionCard {
                    Text("Workspace Connection Issue", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Text(state.message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is UiState.Success -> {
            val ws = state.data
            if (ws == null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (!ws.onboardingComplete) {
                OnboardingWizardScreen(workspace = ws, viewModel = viewModel)
            } else {
                AceMissionControlScaffold(
                    workspace = ws,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AceMissionControlScaffold(
    workspace: UserWorkspace,
    viewModel: AceViewModel,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentSectionName = backStackEntry?.arguments?.getString("sectionName") ?: AceSection.HOME_DASHBOARD.name
    val currentSection = AceSection.entries.firstOrNull { it.name == currentSectionName } ?: AceSection.HOME_DASHBOARD

    val isBusy by viewModel.isBusy.collectAsState()
    val busyLabel by viewModel.busyLabel.collectAsState()
    var showHubSheet by remember { mutableStateOf(false) }

    fun navigateTo(section: AceSection) {
        navController.navigate(AceSectionRoute(section.name)) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
        showHubSheet = false
    }

    if (currentSection != AceSection.HOME_DASHBOARD) {
        BackHandler {
            navigateTo(AceSection.HOME_DASHBOARD)
        }
    }

    if (showHubSheet) {
        ModalBottomSheet(
            onDismissRequest = { showHubSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("PROJECT ACE • 14-SECTION COMMAND HUB", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(420.dp)
                ) {
                    items(AceSection.entries, key = { it.name }) { sec ->
                        val selected = sec == currentSection
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .border(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { navigateTo(sec) }
                                .testTag("hub_item_${sec.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = sec.icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(sec.number, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(sec.shortTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val isExpandedWidth = maxWidth >= 840.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                AceTopCommandBar(
                    workspace = workspace,
                    currentSection = currentSection,
                    isBusy = isBusy,
                    busyLabel = busyLabel,
                    onEmergencyStop = { viewModel.emergencyShutdown() },
                    onOpenNotifications = { navigateTo(AceSection.NOTIFICATIONS) }
                )
            },
            bottomBar = {
                if (!isExpandedWidth) {
                    val primaryTabs = listOf(
                        AceSection.HOME_DASHBOARD,
                        AceSection.RESEARCH_CENTRE,
                        AceSection.SCRIPT_STUDIO,
                        AceSection.VIDEO_PRODUCTION
                    )
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        primaryTabs.forEach { sec ->
                            NavigationBarItem(
                                selected = currentSection == sec,
                                onClick = { navigateTo(sec) },
                                icon = { Icon(sec.icon, contentDescription = sec.title) },
                                label = { Text(sec.shortTitle, maxLines = 1) },
                                modifier = Modifier.testTag("bottom_nav_${sec.name}")
                            )
                        }
                        NavigationBarItem(
                            selected = currentSection !in primaryTabs,
                            onClick = { showHubSheet = true },
                            icon = { Icon(Icons.Rounded.Apps, contentDescription = "Open 14-section studio hub") },
                            label = { Text("All 14") },
                            modifier = Modifier.testTag("bottom_nav_hub")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpandedWidth) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .width(92.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                    ) {
                        AceSection.entries.forEach { sec ->
                            NavigationRailItem(
                                selected = currentSection == sec,
                                onClick = { navigateTo(sec) },
                                icon = { Icon(sec.icon, contentDescription = sec.title) },
                                label = { Text(sec.shortTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("rail_nav_${sec.name}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AceSectionRoute(AceSection.HOME_DASHBOARD.name),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    composable<AceSectionRoute> { entry ->
                        val secName = entry.arguments?.getString("sectionName") ?: AceSection.HOME_DASHBOARD.name
                        val sec = AceSection.entries.firstOrNull { it.name == secName } ?: AceSection.HOME_DASHBOARD
                        when (sec) {
                            AceSection.HOME_DASHBOARD -> HomeDashboardScreen(workspace, viewModel, ::navigateTo)
                            AceSection.AI_AGENTS -> AiAgentsScreen(workspace, viewModel)
                            AceSection.RESEARCH_CENTRE -> ResearchCentreScreen(workspace, viewModel, ::navigateTo)
                            AceSection.CONTENT_CALENDAR -> ContentCalendarScreen(workspace, viewModel, ::navigateTo)
                            AceSection.SCRIPT_STUDIO -> ScriptStudioScreen(workspace, viewModel, ::navigateTo)
                            AceSection.VIDEO_PRODUCTION -> VideoProductionScreen(workspace, viewModel)
                            AceSection.PUBLISHED_CONTENT -> PublishedContentScreen(workspace, viewModel)
                            AceSection.ANALYTICS -> AnalyticsScreen(workspace, viewModel)
                            AceSection.LEARNING_INTELLIGENCE -> LearningIntelligenceScreen(workspace, viewModel)
                            AceSection.INTEGRATIONS -> IntegrationsScreen(workspace, viewModel)
                            AceSection.API_USAGE -> ApiUsageScreen(workspace, viewModel)
                            AceSection.AUTOMATION_SETTINGS -> AutomationSettingsScreen(workspace, viewModel)
                            AceSection.NOTIFICATIONS -> NotificationsScreen(viewModel, ::navigateTo)
                            AceSection.SECURITY_PRIVACY -> SecurityPrivacyScreen(workspace, viewModel) {
                                signOut(credentialManager, scope)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AceTopCommandBar(
    workspace: UserWorkspace,
    currentSection: AceSection,
    isBusy: Boolean,
    busyLabel: String,
    onEmergencyStop: () -> Unit,
    onOpenNotifications: () -> Unit
) {
    val engState = workspace.engineStateEnum()
    val stateColor = when (engState) {
        EngineState.RUNNING -> SignalEmerald
        EngineState.PAUSED -> TelemetryAmber
        EngineState.EMERGENCY_SHUTDOWN -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ACE • ${currentSection.number} ${currentSection.title.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = workspace.brandName.ifBlank { "Project ACE" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusBadge(text = engState.name, color = stateColor)
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("top_notifications_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = "Open Notifications",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onEmergencyStop,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.16f))
                            .minimumInteractiveComponentSize()
                            .testTag("top_kill_switch_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Emergency Shutdown",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (isBusy) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = MaterialTheme.colorScheme.primary
                )
                if (busyLabel.isNotBlank()) {
                    Text(
                        text = busyLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
