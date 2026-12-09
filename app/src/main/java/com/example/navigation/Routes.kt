package com.example.navigation

import com.example.domain.model.ToolType
import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable data object Splash : AppRoute
    @Serializable data object Onboarding1 : AppRoute
    @Serializable data object Onboarding2 : AppRoute
    @Serializable data object AllowAccess : AppRoute
    @Serializable data object AllSet : AppRoute

    @Serializable data object Home : AppRoute
    @Serializable data class Files(val focusSearch: Boolean = false) : AppRoute
    @Serializable data object Tools : AppRoute
    @Serializable data object Bookmarks : AppRoute
    @Serializable data object Settings : AppRoute

    @Serializable data class Viewer(val encodedUri: String, val initialPage: Int = 0) : AppRoute
    @Serializable data class EditPdf(val encodedUri: String, val initialSegment: Int = 0) : AppRoute
    @Serializable data class Annotate(val encodedUri: String) : AppRoute
    @Serializable data object TextFiles : AppRoute
    @Serializable data class TextViewer(
        val encodedUri: String,
        val isDocx: Boolean = false,
        val isPptx: Boolean = false
    ) : AppRoute
    @Serializable data object MoreFilesTools : AppRoute
    @Serializable data class ToolFlow(val tool: ToolType, val preselectedEncodedUri: String? = null) : AppRoute
    @Serializable data object PdfMaker : AppRoute
    @Serializable data object Premium : AppRoute
}
