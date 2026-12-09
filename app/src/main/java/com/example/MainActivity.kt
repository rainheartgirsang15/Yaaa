package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.ai.configureAppCheck
import com.example.ui.ApkForgeViewModel
import com.example.ui.components.AiInspectorBottomSheet
import com.example.ui.screens.ArchiveScreen
import com.example.ui.screens.DexDecompilerScreen
import com.example.ui.screens.DexGuideScreen
import com.example.ui.screens.ManifestScreen
import com.example.ui.theme.ApkForgeTheme

const val ROUTE_ARCHIVE = "archive"
const val ROUTE_MANIFEST = "manifest"
const val ROUTE_DEX = "dex"
const val ROUTE_GUIDE = "guide"

private data class ForgeDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val FORGE_DESTINATIONS = listOf(
    ForgeDestination(
        route = ROUTE_ARCHIVE,
        label = "Arsip",
        selectedIcon = Icons.Rounded.FolderZip,
        unselectedIcon = Icons.Outlined.FolderZip
    ),
    ForgeDestination(
        route = ROUTE_MANIFEST,
        label = "Manifes",
        selectedIcon = Icons.Rounded.Description,
        unselectedIcon = Icons.Outlined.Description
    ),
    ForgeDestination(
        route = ROUTE_DEX,
        label = "DEX",
        selectedIcon = Icons.Rounded.Memory,
        unselectedIcon = Icons.Outlined.Memory
    ),
    ForgeDestination(
        route = ROUTE_GUIDE,
        label = "Fungsi DEX",
        selectedIcon = Icons.AutoMirrored.Rounded.Help,
        unselectedIcon = Icons.AutoMirrored.Outlined.HelpOutline
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before setContent or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            ApkForgeTheme {
                ApkForgeApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkForgeApp(
    viewModel: ApkForgeViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openUri(context, uri)
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            viewModel.exportModifiedArchive(context, uri)
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        FORGE_DESTINATIONS.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        FORGE_DESTINATIONS.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_ARCHIVE
                    ) {
                        composable(ROUTE_ARCHIVE) {
                            ArchiveScreen(
                                uiState = uiState,
                                onPickFile = {
                                    openDocumentLauncher.launch(
                                        arrayOf(
                                            "application/vnd.android.package-archive",
                                            "application/zip",
                                            "application/octet-stream",
                                            "*/*"
                                        )
                                    )
                                },
                                onLoadSelfApk = { viewModel.loadSelfApk(context) },
                                onTargetBaseNameChange = viewModel::updateTargetBaseName,
                                onTargetExtensionChange = viewModel::updateTargetExtension,
                                onSearchQueryChange = viewModel::updateEntrySearch,
                                onCategorySelected = viewModel::selectCategoryFilter,
                                onRenameEntry = viewModel::renameEntry,
                                onToggleRemoveEntry = viewModel::toggleRemoveEntry,
                                onExportArchive = {
                                    createDocumentLauncher.launch(uiState.outputFileName)
                                },
                                onNavigateToDex = { navigateToTab(ROUTE_DEX) },
                                onNavigateToManifest = { navigateToTab(ROUTE_MANIFEST) }
                            )
                        }

                        composable(ROUTE_MANIFEST) {
                            ManifestScreen(
                                uiState = uiState,
                                onLoadSelfApk = { viewModel.loadSelfApk(context) },
                                onUpdateCoreFields = viewModel::updateManifestCoreFields,
                                onAddPermission = viewModel::addManifestPermission,
                                onRemovePermission = viewModel::removeManifestPermission,
                                onExplainPermissionFast = viewModel::explainPermissionFast,
                                onAnalyzeManifestAi = viewModel::analyzeManifestWithAi
                            )
                        }

                        composable(ROUTE_DEX) {
                            DexDecompilerScreen(
                                uiState = uiState,
                                onLoadSelfApk = { viewModel.loadSelfApk(context) },
                                onSelectDexFile = viewModel::loadDexFile,
                                onSearchChange = viewModel::updateDexClassSearch,
                                onSelectClass = viewModel::selectDexClass,
                                onClearSelectedClass = viewModel::clearSelectedClass,
                                onSelectViewMode = viewModel::selectDexViewMode,
                                onDecompileWithAi = viewModel::decompileClassWithAi
                            )
                        }

                        composable(ROUTE_GUIDE) {
                            DexGuideScreen(
                                onAskAi = viewModel::askAboutDexGuide
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.showAiSheet) {
        AiInspectorBottomSheet(
            title = uiState.aiSheetTitle,
            aiState = uiState.aiState,
            onDismiss = viewModel::dismissAiSheet
        )
    }
}
