package com.bolform.app.ui.navigation

sealed class Screen(val route: String) {
    object Dictation : Screen("dictation")
    object Review : Screen("review")
    object LinkPortals : Screen("link_portals")
    object Report : Screen("report")
}
