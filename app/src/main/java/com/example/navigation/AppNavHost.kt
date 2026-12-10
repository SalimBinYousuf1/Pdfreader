package com.example.navigation

import android.Manifest
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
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
import com.example.util.AppLogger
import com.example.util.DeviceStoragePermissionHelper
import com.example.util.PdfNotificationHelper
import com.example.util.safeLaunch
import com.example.util.safeStartActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val lifecycleOwner = LocalLifecycleOwner.current

    val allowAccessSnackbarState = remember { SnackbarHostState() }
    var awaitingAllFilesReturn by remember { mutableStateOf(false) }

    LaunchedEffect(browseRootUri) {
        runCatching { container.fileRepository.syncAllAccessibleDocuments(browseRootUri) }
    }

    DisposableEffect(lifecycleOwner, browseRootUri) {
        var mediaSyncJob: Job? = null
        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                mediaSyncJob?.cancel()
                mediaSyncJob = scope.launch {
                    delay(600L)
                    runCatching { container.fileRepository.syncAllAccessibleDocuments(browseRootUri) }
                }
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Files.getContentUri("external"),
                true,
                contentObserver
            )
        }

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    runCatching { container.fileRepository.syncAllAccessibleDocuments(browseRootUri) }
                }
                if (awaitingAllFilesReturn) {
                    awaitingAllFilesReturn = false
                    if (DeviceStoragePermissionHelper.hasAllFilesAccess(context)) {
                        scope.launch {
                            container.preferences.setPermissionPromptDismissed(true)
                        }
                        if (navController.currentDestination?.hasRoute<AppRoute.AllowAccess>() == true) {
                            runCatching {
                                navController.navigate(AppRoute.AllSet) { launchSingleTop = true }
                            }
                        }
                    } else {
                        scope.launch {
                            allowAccessSnackbarState.showSnackbar(
                                context.getString(R.string.access_cancelled_hint)
                            )
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            mediaSyncJob?.cancel()
            runCatching { context.contentResolver.unregisterContentObserver(contentObserver) }
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var isHandlingExternalOpen by remember { mutableStateOf(false) }

    fun openFileItem(item: FileItem, popSplashToHome: Boolean = false) {
        val encoded = Uri.encode(item.uri)
        val dest: AppRoute = when (item.type) {
            DocType.Txt -> AppRoute.TextViewer(encoded, isDocx = false, isPptx = false)
            DocType.Docx -> AppRoute.TextViewer(encoded, isDocx = true, isPptx = false)
            DocType.Pptx -> AppRoute.TextViewer(encoded, isDocx = false, isPptx = true)
            DocType.Xlsx -> AppRoute.ToolFlow(ToolType.EXCEL_TO_PDF, preselectedEncodedUri = encoded)
            else -> AppRoute.Viewer(encoded)
        }
        runCatching {
            if (popSplashToHome && navController.currentDestination?.hasRoute<AppRoute.Splash>() == true) {
                navController.navigate(AppRoute.Home) {
                    popUpTo(AppRoute.Splash) { inclusive = true }
                    launchSingleTop = true
                }
            }
            navController.navigate(dest) {
                launchSingleTop = true
            }
        }.onFailure { AppLogger.e("openFileItem navigation failed", it) }
    }

    suspend fun openUriDirectly(uri: Uri, popSplashToHome: Boolean = false) {
        val item = runCatching { container.fileRepository.importUri(uri, markOpened = true) }
            .onFailure { AppLogger.e("importUri failed for $uri", it) }
            .getOrNull()
        withContext(Dispatchers.Main) {
            if (item != null) {
                openFileItem(item, popSplashToHome = popSplashToHome)
            } else {
                val viewerDest = AppRoute.Viewer(Uri.encode(uri.toString()))
                runCatching {
                    if (popSplashToHome && navController.currentDestination?.hasRoute<AppRoute.Splash>() == true) {
                        navController.navigate(AppRoute.Home) {
                            popUpTo(AppRoute.Splash) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                    navController.navigate(viewerDest) {
                        launchSingleTop = true
                    }
                }.onFailure { AppLogger.e("openUriDirectly fallback navigation failed", it) }
            }
        }
    }

    val devicePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch { openUriDirectly(uri) }
        }
    }

    val onboardingMultiFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { uri ->
                    runCatching { container.fileRepository.importUri(uri, markOpened = false) }
                }
                withContext(Dispatchers.Main) {
                    if (navController.currentDestination?.hasRoute<AppRoute.AllowAccess>() == true) {
                        runCatching {
                            navController.navigate(AppRoute.AllSet) { launchSingleTop = true }
                        }
                    }
                }
            }
        } else {
            scope.launch {
                allowAccessSnackbarState.showSnackbar(context.getString(R.string.access_cancelled_hint))
            }
        }
    }

    val legacyReadStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || DeviceStoragePermissionHelper.hasAllFilesAccess(context)) {
            scope.launch {
                container.preferences.setPermissionPromptDismissed(true)
                runCatching { container.fileRepository.syncAllAccessibleDocuments(browseRootUri) }
            }
            if (navController.currentDestination?.hasRoute<AppRoute.AllowAccess>() == true) {
                runCatching {
                    navController.navigate(AppRoute.AllSet) { launchSingleTop = true }
                }
            }
        } else {
            scope.launch {
                allowAccessSnackbarState.showSnackbar(context.getString(R.string.access_cancelled_hint))
            }
        }
    }

    fun requestOnboardingAllFilesAccess() {
        if (DeviceStoragePermissionHelper.hasAllFilesAccess(context)) {
            scope.launch {
                container.preferences.setPermissionPromptDismissed(true)
                runCatching { container.fileRepository.syncAllAccessibleDocuments(browseRootUri) }
            }
            if (navController.currentDestination?.hasRoute<AppRoute.AllowAccess>() == true) {
                runCatching {
                    navController.navigate(AppRoute.AllSet) { launchSingleTop = true }
                }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            awaitingAllFilesReturn = true
            val opened = DeviceStoragePermissionHelper.openAllFilesAccessSettings(context)
            if (!opened) {
                awaitingAllFilesReturn = false
                scope.launch {
                    allowAccessSnackbarState.showSnackbar(context.getString(R.string.error_no_file_picker))
                }
            }
        } else {
            legacyReadStorageLauncher.safeLaunch(Manifest.permission.READ_EXTERNAL_STORAGE) {
                scope.launch {
                    allowAccessSnackbarState.showSnackbar(context.getString(R.string.access_cancelled_hint))
                }
            }
        }
    }

    val onboardingNotificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        requestOnboardingAllFilesAccess()
    }

    fun navigateSafe(
        route: AppRoute,
        builder: androidx.navigation.NavOptionsBuilder.() -> Unit = { launchSingleTop = true }
    ) {
        runCatching {
            navController.navigate(route, builder)
        }.onFailure { AppLogger.e("Navigation failed for $route", it) }
    }

    fun popBackStackSafe() {
        runCatching {
            if (!navController.popBackStack()) {
                navController.navigate(AppRoute.Home) { launchSingleTop = true }
            }
        }.onFailure { AppLogger.e("popBackStack failed", it) }
    }

    fun navigateBottomTab(tab: BottomNavTab) {
        val dest: AppRoute = when (tab) {
            BottomNavTab.HOME -> AppRoute.Home
            BottomNavTab.FILES -> AppRoute.Files()
            BottomNavTab.TOOLS -> AppRoute.Tools
            BottomNavTab.BOOKMARKS -> AppRoute.Bookmarks
            BottomNavTab.SETTINGS -> AppRoute.Settings
        }
        navigateSafe(dest) {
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
                hasPendingExternalUri = externalOpenUri != null || isHandlingExternalOpen,
                onNavigateToHome = {
                    if (navController.currentDestination?.hasRoute<AppRoute.Splash>() == true) {
                        runCatching {
                            navController.navigate(AppRoute.Home) {
                                popUpTo(AppRoute.Splash) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                },
                onNavigateToOnboarding = {
                    if (navController.currentDestination?.hasRoute<AppRoute.Splash>() == true) {
                        runCatching {
                            navController.navigate(AppRoute.Onboarding1) {
                                popUpTo(AppRoute.Splash) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                }
            )
        }

        composable<AppRoute.Onboarding1> {
            Onboarding1Screen(
                onNext = {
                    if (navController.currentDestination?.hasRoute<AppRoute.Onboarding1>() == true) {
                        runCatching { navController.navigate(AppRoute.Onboarding2) { launchSingleTop = true } }
                    }
                },
                onSkip = {
                    if (navController.currentDestination?.hasRoute<AppRoute.Onboarding1>() == true) {
                        runCatching { navController.navigate(AppRoute.AllowAccess) { launchSingleTop = true } }
                    }
                }
            )
        }

        composable<AppRoute.Onboarding2> {
            Onboarding2Screen(
                onGetStarted = {
                    if (navController.currentDestination?.hasRoute<AppRoute.Onboarding2>() == true) {
                        runCatching { navController.navigate(AppRoute.AllowAccess) { launchSingleTop = true } }
                    }
                },
                onSkip = {
                    if (navController.currentDestination?.hasRoute<AppRoute.Onboarding2>() == true) {
                        runCatching { navController.navigate(AppRoute.AllowAccess) { launchSingleTop = true } }
                    }
                }
            )
        }

        composable<AppRoute.AllowAccess> {
            AllowAccessScreen(
                snackbarHostState = allowAccessSnackbarState,
                onAllowAccess = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !PdfNotificationHelper.hasNotificationPermission(context)
                    ) {
                        val requested = onboardingNotificationLauncher.safeLaunch(
                            Manifest.permission.POST_NOTIFICATIONS
                        )
                        if (!requested) {
                            requestOnboardingAllFilesAccess()
                        }
                    } else {
                        requestOnboardingAllFilesAccess()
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
                onContinue = { navigateSafe(AppRoute.AllSet) }
            )
        }

        composable<AppRoute.AllSet> {
            AllSetScreen(
                onFinish = {
                    scope.launch {
                        container.preferences.setOnboardingDone(true)
                        withContext(Dispatchers.Main) {
                            runCatching {
                                navController.navigate(AppRoute.Home) {
                                    popUpTo(navController.graph.id) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }.onFailure { AppLogger.e("AllSet finish navigation failed", it) }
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
                    navigateSafe(AppRoute.Files(focusSearch = focusSearch)) {
                        popUpTo(AppRoute.Home) { saveState = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToTools = { navigateBottomTab(BottomNavTab.TOOLS) },
                onNavigateToTextDocs = { navigateSafe(AppRoute.TextFiles) },
                onNavigateToMoreTools = { navigateSafe(AppRoute.MoreFilesTools) },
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
                onOpenPdfMaker = { navigateSafe(AppRoute.PdfMaker) },
                onSelectBottomTab = ::navigateBottomTab
            )
        }

        composable<AppRoute.Tools> {
            ToolsScreen(
                onClose = {
                    popBackStackSafe()
                },
                onOpenPdfMaker = { navigateSafe(AppRoute.PdfMaker) },
                onSelectTool = { tool -> navigateSafe(AppRoute.ToolFlow(tool)) },
                onSelectBottomTab = ::navigateBottomTab
            )
        }

        composable<AppRoute.Bookmarks> {
            val vm: BookmarksViewModel = viewModel(factory = BookmarksViewModel.Factory(container))
            BookmarksRoute(
                viewModel = vm,
                onOpenBookmark = { uri, page ->
                    navigateSafe(AppRoute.Viewer(Uri.encode(uri), initialPage = page))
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
                onBack = { popBackStackSafe() },
                onOpenEdit = { uri -> navigateSafe(AppRoute.EditPdf(Uri.encode(uri))) },
                onOpenAnnotate = { uri -> navigateSafe(AppRoute.Annotate(Uri.encode(uri))) }
            )
        }

        composable<AppRoute.EditPdf> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.EditPdf>()
            val vm: EditPdfViewModel = viewModel(
                factory = EditPdfViewModel.Factory(container, route.encodedUri, route.initialSegment)
            )
            EditPdfRoute(
                viewModel = vm,
                onBack = { popBackStackSafe() },
                onSavedAndReturn = { popBackStackSafe() },
                onOpenAnnotate = {
                    navigateSafe(AppRoute.Annotate(route.encodedUri))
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
                onBack = { popBackStackSafe() }
            )
        }

        composable<AppRoute.TextFiles> {
            TextFilesRoute(
                onBack = { popBackStackSafe() },
                onPickedFile = { uri -> scope.launch { openUriDirectly(uri) } },
                onNavigateToMoreTools = { navigateSafe(AppRoute.MoreFilesTools) }
            )
        }

        composable<AppRoute.TextViewer> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.TextViewer>()
            val vm: TextViewerViewModel = viewModel(
                factory = TextViewerViewModel.Factory(container, route.encodedUri, route.isDocx, route.isPptx)
            )
            TextViewerRoute(
                viewModel = vm,
                onBack = { popBackStackSafe() }
            )
        }

        composable<AppRoute.MoreFilesTools> {
            MoreFilesToolsScreen(
                onBack = { popBackStackSafe() },
                onSeeAllTools = { navigateBottomTab(BottomNavTab.TOOLS) },
                onSelectTool = { tool -> navigateSafe(AppRoute.ToolFlow(tool)) },
                onPickedCloudFile = { uri -> scope.launch { openUriDirectly(uri) } },
                onSharePickedFile = { uri ->
                    val item = container.fileRepository.importUri(uri, markOpened = false)
                    val intent = container.shareHelper.buildShareIntent(
                        uri.toString(),
                        item?.name ?: "Document",
                        item?.mimeType
                    )
                    if (intent != null) safeStartActivity(context, intent) else false
                },
                onOpenPremium = { navigateSafe(AppRoute.Premium) },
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
                onBack = { popBackStackSafe() },
                onOpenPdf = { uriStr ->
                    navigateSafe(AppRoute.Viewer(Uri.encode(uriStr)))
                },
                onOpenDocx = { uriStr ->
                    navigateSafe(AppRoute.TextViewer(Uri.encode(uriStr), isDocx = true))
                }
            )
        }

        composable<AppRoute.PdfMaker> {
            val vm: PdfMakerViewModel = viewModel(factory = PdfMakerViewModel.Factory(container))
            PdfMakerRoute(
                viewModel = vm,
                onBack = { popBackStackSafe() },
                onCreatedAndOpenViewer = { item ->
                    navigateSafe(AppRoute.Viewer(Uri.encode(item.uri))) {
                        if (navController.currentDestination?.hasRoute<AppRoute.PdfMaker>() == true) {
                            popUpTo(AppRoute.PdfMaker) { inclusive = true }
                        }
                        launchSingleTop = true
                    }
                },
                onCreatedAndOpenEditor = { item ->
                    navigateSafe(AppRoute.EditPdf(Uri.encode(item.uri))) {
                        if (navController.currentDestination?.hasRoute<AppRoute.PdfMaker>() == true) {
                            popUpTo(AppRoute.PdfMaker) { inclusive = true }
                        }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<AppRoute.Premium> {
            PremiumScreen(onBack = { popBackStackSafe() })
        }
    }

    LaunchedEffect(externalOpenUri) {
        if (externalOpenUri != null) {
            isHandlingExternalOpen = true
            try {
                val onSplash = navController.currentDestination?.hasRoute<AppRoute.Splash>() == true
                openUriDirectly(externalOpenUri, popSplashToHome = onSplash)
            } finally {
                isHandlingExternalOpen = false
                onConsumedExternalUri()
            }
        }
    }
}
