package com.example.navigation

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.AppContainer
import com.example.R
import com.example.domain.model.DocType
import com.example.domain.model.FileItem
import com.example.domain.model.ToolType
import com.example.feature.annotate.AnnotateRoute
import com.example.feature.annotate.AnnotateViewModel
import com.example.feature.bookmarks.BookmarksRoute
import com.example.feature.bookmarks.BookmarksViewModel
import com.example.feature.edit.EditPdfRoute
import com.example.feature.edit.EditPdfViewModel
import com.example.feature.files.FilesRoute
import com.example.feature.files.FilesViewModel
import com.example.feature.home.HomeRoute
import com.example.feature.home.HomeViewModel
import com.example.feature.maker.PdfMakerRoute
import com.example.feature.maker.PdfMakerViewModel
import com.example.feature.more.MoreFilesToolsScreen
import com.example.feature.onboarding.AllSetScreen
import com.example.feature.onboarding.AllowAccessScreen
import com.example.feature.onboarding.Onboarding1Screen
import com.example.feature.onboarding.Onboarding2Screen
import com.example.feature.onboarding.SplashScreen
import com.example.feature.premium.PremiumScreen
import com.example.feature.settings.SettingsRoute
import com.example.feature.settings.SettingsViewModel
import com.example.feature.text.TextFilesRoute
import com.example.feature.text.TextViewerRoute
import com.example.feature.text.TextViewerViewModel
import com.example.feature.tools.ToolFlowRoute
import com.example.feature.tools.ToolFlowViewModel
import com.example.feature.tools.ToolsScreen
import com.example.feature.viewer.ViewerRoute
import com.example.feature.viewer.ViewerViewModel
import com.example.ui.components.BottomNavTab
import com.example.ui.components.rememberAnimationsEnabled
import com.example.util.SafInitialUriHelper
import com.example.util.safeLaunch
import com.example.util.safeStartActivity
import kotlinx.coroutines.launch

@Composable
fun SaWLimNavHost(
    container: AppContainer,
    externalOpenUri: Uri?,
    onConsumedExternalUri: () -> Unit,
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onboardingDone by container.preferences.onboardingDone.collectAsStateWithLifecycle(initialValue = null)
    val animationsEnabled = rememberAnimationsEnabled()

    val browseRootUri by container.preferences.browseRootUri.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(browseRootUri) {
        val root = browseRootUri
        if (!root.isNullOrBlank()) {
            runCatching { container.fileRepository.syncBrowseFolder(Uri.parse(root)) }
        }
    }

    val allowAccessSnackbarState = remember { SnackbarHostState() }

    fun openFileItem(item: FileItem, popSplashToHome: Boolean = false) {
        val encoded = Uri.encode(item.uri)
        val dest: AppRoute = when (item.type) {
            DocType.Txt -> AppRoute.TextViewer(encoded, isDocx = false, isPptx = false)
            DocType.Docx -> AppRoute.TextViewer(encoded, isDocx = true, isPptx = false)
            DocType.Pptx -> AppRoute.TextViewer(encoded, isDocx = false, isPptx = true)
            DocType.Xlsx -> AppRoute.ToolFlow(ToolType.EXCEL_TO_PDF, preselectedEncodedUri = encoded)
            else -> AppRoute.Viewer(encoded)
        }
        if (popSplashToHome) {
            navController.navigate(AppRoute.Home) {
                popUpTo(AppRoute.Splash) { inclusive = true }
                launchSingleTop = true
            }
            navController.navigate(dest)
        } else {
            navController.navigate(dest)
        }
    }

    fun openUriDirectly(uri: Uri, popSplashToHome: Boolean = false) {
        scope.launch {
            val item = container.fileRepository.importUri(uri, markOpened = true)
            if (item != null) {
                openFileItem(item, popSplashToHome = popSplashToHome)
            } else {
                val viewerDest = AppRoute.Viewer(Uri.encode(uri.toString()))
                if (popSplashToHome) {
                    navController.navigate(AppRoute.Home) {
                        popUpTo(AppRoute.Splash) { inclusive = true }
                        launchSingleTop = true
                    }
                }
                navController.navigate(viewerDest)
            }
        }
    }

    LaunchedEffect(externalOpenUri) {
        if (externalOpenUri != null) {
            val onSplash = navController.currentBackStackEntry?.destination?.route
                ?.contains("Splash") == true
            openUriDirectly(externalOpenUri, popSplashToHome = onSplash)
            onConsumedExternalUri()
        }
    }

    val devicePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) openUriDirectly(uri)
    }

    val onboardingMultiFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { uri ->
                    runCatching { container.fileRepository.importUri(uri, markOpened = false) }
                }
                navController.navigate(AppRoute.AllSet)
            }
        } else {
            scope.launch {
                allowAccessSnackbarState.showSnackbar(context.getString(R.string.access_cancelled_hint))
            }
        }
    }

    val treeAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            container.uriResolver.takePersistableTreePermission(treeUri)
            scope.launch {
                container.preferences.setBrowseRootUri(treeUri.toString())
                container.fileRepository.syncBrowseFolder(treeUri)
            }
            navController.navigate(AppRoute.AllSet)
        } else {
            scope.launch {
                allowAccessSnackbarState.showSnackbar(context.getString(R.string.access_cancelled_hint))
            }
        }
    }

    fun navigateBottomTab(tab: BottomNavTab) {
        val dest: AppRoute = when (tab) {
            BottomNavTab.HOME -> AppRoute.Home
            BottomNavTab.FILES -> AppRoute.Files()
            BottomNavTab.TOOLS -> AppRoute.Tools
            BottomNavTab.BOOKMARKS -> AppRoute.Bookmarks
            BottomNavTab.SETTINGS -> AppRoute.Settings
        }
        navController.navigate(dest) {
            popUpTo(AppRoute.Home) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = AppRoute.Splash,
        enterTransition = {
            if (animationsEnabled) {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(tween(180))
            } else {
                fadeIn(tween(0))
            }
        },
        exitTransition = {
            if (animationsEnabled) {
                fadeOut(tween(150))
            } else {
                fadeOut(tween(0))
            }
        },
        popEnterTransition = {
            if (animationsEnabled) {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(tween(180))
            } else {
                fadeIn(tween(0))
            }
        },
        popExitTransition = {
            if (animationsEnabled) {
                fadeOut(tween(150))
            } else {
                fadeOut(tween(0))
            }
        }
    ) {
        composable<AppRoute.Splash> {
            SplashScreen(
                onboardingDone = onboardingDone,
                hasPendingExternalUri = externalOpenUri != null,
                onNavigateToHome = {
                    navController.navigate(AppRoute.Home) {
                        popUpTo(AppRoute.Splash) { inclusive = true }
                    }
                },
                onNavigateToOnboarding = {
                    navController.navigate(AppRoute.Onboarding1) {
                        popUpTo(AppRoute.Splash) { inclusive = true }
                    }
                }
            )
        }

        composable<AppRoute.Onboarding1> {
            Onboarding1Screen(
                onNext = { navController.navigate(AppRoute.Onboarding2) },
                onSkip = { navController.navigate(AppRoute.AllowAccess) }
            )
        }

        composable<AppRoute.Onboarding2> {
            Onboarding2Screen(
                onGetStarted = { navController.navigate(AppRoute.AllowAccess) },
                onSkip = { navController.navigate(AppRoute.AllowAccess) }
            )
        }

        composable<AppRoute.AllowAccess> {
            AllowAccessScreen(
                snackbarHostState = allowAccessSnackbarState,
                onAllowAccess = {
                    val initialUri = SafInitialUriHelper.defaultDocumentsInitialUri()
                    val launchedWithInitial = if (initialUri != null) {
                        treeAccessLauncher.safeLaunch(initialUri)
                    } else {
                        false
                    }
                    if (!launchedWithInitial) {
                        treeAccessLauncher.safeLaunch(null) {
                            scope.launch {
                                allowAccessSnackbarState.showSnackbar(
                                    context.getString(R.string.error_no_file_picker)
                                )
                            }
                        }
                    }
                },
                onPickFilesDirectly = {
                    onboardingMultiFilesLauncher.safeLaunch(
                        arrayOf(
                            DocType.Pdf.mimeType,
                            "application/x-pdf",
                            DocType.Txt.mimeType,
                            DocType.Docx.mimeType,
                            DocType.Xlsx.mimeType,
                            DocType.Pptx.mimeType
                        )
                    ) {
                        scope.launch {
                            allowAccessSnackbarState.showSnackbar(
                                context.getString(R.string.error_no_file_picker)
                            )
                        }
                    }
                },
                onContinue = { navController.navigate(AppRoute.AllSet) }
            )
        }

        composable<AppRoute.AllSet> {
            AllSetScreen(
                onFinish = {
                    scope.launch {
                        container.preferences.setOnboardingDone(true)
                        navController.navigate(AppRoute.Home) {
                            popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable<AppRoute.Home> {
            val vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory(container))
            HomeRoute(
                viewModel = vm,
                onOpenFile = { file -> openFileItem(file) },
                onNavigateToFiles = { focusSearch ->
                    navController.navigate(AppRoute.Files(focusSearch = focusSearch)) {
                        popUpTo(AppRoute.Home) { saveState = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToTools = { navigateBottomTab(BottomNavTab.TOOLS) },
                onNavigateToTextDocs = { navController.navigate(AppRoute.TextFiles) },
                onNavigateToMoreTools = { navController.navigate(AppRoute.MoreFilesTools) },
                onOpenDevicePicker = {
                    devicePickerLauncher.safeLaunch(
                        arrayOf(
                            DocType.Pdf.mimeType,
                            "application/x-pdf",
                            DocType.Txt.mimeType,
                            DocType.Docx.mimeType,
                            DocType.Xlsx.mimeType,
                            DocType.Pptx.mimeType
                        )
                    ) {
                        Toast.makeText(context, R.string.error_no_file_picker, Toast.LENGTH_SHORT).show()
                    }
                },
                onSelectBottomTab = ::navigateBottomTab
            )
        }

        composable<AppRoute.Files> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.Files>()
            val vm: FilesViewModel = viewModel(factory = FilesViewModel.Factory(container))
            FilesRoute(
                viewModel = vm,
                focusSearch = route.focusSearch,
                onOpenFile = { file -> openFileItem(file) },
                onOpenPdfMaker = { navController.navigate(AppRoute.PdfMaker) },
                onSelectBottomTab = ::navigateBottomTab
            )
        }

        composable<AppRoute.Tools> {
            ToolsScreen(
                onClose = {
                    if (!navController.popBackStack()) {
                        navigateBottomTab(BottomNavTab.HOME)
                    }
                },
                onOpenPdfMaker = { navController.navigate(AppRoute.PdfMaker) },
                onSelectTool = { tool -> navController.navigate(AppRoute.ToolFlow(tool)) },
                onSelectBottomTab = ::navigateBottomTab
            )
        }

        composable<AppRoute.Bookmarks> {
            val vm: BookmarksViewModel = viewModel(factory = BookmarksViewModel.Factory(container))
            BookmarksRoute(
                viewModel = vm,
                onOpenBookmark = { uri, page ->
                    navController.navigate(AppRoute.Viewer(Uri.encode(uri), initialPage = page))
                },
                onSelectBottomTab = ::navigateBottomTab
            )
        }

        composable<AppRoute.Settings> {
            val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(container))
            SettingsRoute(
                viewModel = vm,
                onSelectBottomTab = ::navigateBottomTab
            )
        }

        composable<AppRoute.Viewer> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.Viewer>()
            val vm: ViewerViewModel = viewModel(
                factory = ViewerViewModel.Factory(container, route.encodedUri, route.initialPage)
            )
            ViewerRoute(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenEdit = { uri -> navController.navigate(AppRoute.EditPdf(Uri.encode(uri))) },
                onOpenAnnotate = { uri -> navController.navigate(AppRoute.Annotate(Uri.encode(uri))) }
            )
        }

        composable<AppRoute.EditPdf> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.EditPdf>()
            val vm: EditPdfViewModel = viewModel(
                factory = EditPdfViewModel.Factory(container, route.encodedUri, route.initialSegment)
            )
            EditPdfRoute(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onSavedAndReturn = { navController.popBackStack() },
                onOpenAnnotate = {
                    navController.navigate(AppRoute.Annotate(route.encodedUri))
                }
            )
        }

        composable<AppRoute.Annotate> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.Annotate>()
            val vm: AnnotateViewModel = viewModel(
                factory = AnnotateViewModel.Factory(container, route.encodedUri)
            )
            AnnotateRoute(
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }

        composable<AppRoute.TextFiles> {
            TextFilesRoute(
                onBack = { navController.popBackStack() },
                onPickedFile = { uri -> openUriDirectly(uri) },
                onNavigateToMoreTools = { navController.navigate(AppRoute.MoreFilesTools) }
            )
        }

        composable<AppRoute.TextViewer> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.TextViewer>()
            val vm: TextViewerViewModel = viewModel(
                factory = TextViewerViewModel.Factory(container, route.encodedUri, route.isDocx, route.isPptx)
            )
            TextViewerRoute(
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }

        composable<AppRoute.MoreFilesTools> {
            MoreFilesToolsScreen(
                onBack = { navController.popBackStack() },
                onSeeAllTools = { navigateBottomTab(BottomNavTab.TOOLS) },
                onSelectTool = { tool -> navController.navigate(AppRoute.ToolFlow(tool)) },
                onPickedCloudFile = { uri -> openUriDirectly(uri) },
                onSharePickedFile = { uri ->
                    val item = container.fileRepository.importUri(uri, markOpened = false)
                    val intent = container.shareHelper.buildShareIntent(
                        uri.toString(),
                        item?.name ?: "Document",
                        item?.mimeType
                    )
                    if (intent != null) safeStartActivity(context, intent) else false
                },
                onOpenPremium = { navController.navigate(AppRoute.Premium) },
                onSelectBottomTab = ::navigateBottomTab
            )
        }

        composable<AppRoute.ToolFlow> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.ToolFlow>()
            val vm: ToolFlowViewModel = viewModel(
                factory = ToolFlowViewModel.Factory(container, route.tool, route.preselectedEncodedUri)
            )
            ToolFlowRoute(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenPdf = { uriStr ->
                    navController.navigate(AppRoute.Viewer(Uri.encode(uriStr)))
                },
                onOpenDocx = { uriStr ->
                    navController.navigate(AppRoute.TextViewer(Uri.encode(uriStr), isDocx = true))
                }
            )
        }

        composable<AppRoute.PdfMaker> {
            val vm: PdfMakerViewModel = viewModel(factory = PdfMakerViewModel.Factory(container))
            PdfMakerRoute(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onCreatedAndOpenViewer = { item ->
                    navController.navigate(AppRoute.Viewer(Uri.encode(item.uri))) {
                        popUpTo(AppRoute.PdfMaker) { inclusive = true }
                    }
                },
                onCreatedAndOpenEditor = { item ->
                    navController.navigate(AppRoute.EditPdf(Uri.encode(item.uri))) {
                        popUpTo(AppRoute.PdfMaker) { inclusive = true }
                    }
                }
            )
        }

        composable<AppRoute.Premium> {
            PremiumScreen(onBack = { navController.popBackStack() })
        }
    }
}
