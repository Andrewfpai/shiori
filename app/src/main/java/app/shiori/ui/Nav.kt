package app.shiori.ui

import app.shiori.data.Doc

sealed interface Screen {
    data object Home : Screen
    data object Highlights : Screen
    data class Folder(val rel: String) : Screen
    data class Reader(val rel: String, val page: Int? = null) : Screen
    data object Wifi : Screen
    data object Settings : Screen
    data object Trash : Screen
}

/** What every screen can ask the app to do. */
class Nav(
    val open: (Screen) -> Unit,
    /** Switch between the two tabs, clearing anything opened on top. */
    val tab: (Screen) -> Unit,
    val back: () -> Unit,
    val toast: (String) -> Unit,
    /** Show the "Add" sheet, adding into this folder ("" for the top). */
    val add: (String) -> Unit,
    /** Show the actions sheet for a file. */
    val docActions: (Doc) -> Unit,
    /** Run library work and show its error, if any, as a toast. */
    val run: (suspend () -> Unit) -> Unit,
)
