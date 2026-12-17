package app.shiori

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Small preferences kept on the phone (not in the library folder). */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("shiori", Context.MODE_PRIVATE)

    /** "auto", "light" or "dark". */
    var themeMode by mutableStateOf(prefs.getString("theme", "auto") ?: "auto")
        private set

    /** "warm", "paper" or "night". */
    var readerTheme by mutableStateOf(prefs.getString("reader", "warm") ?: "warm")
        private set

    var textSize by mutableIntStateOf(prefs.getInt("textSize", 17))
        private set

    /** How folders show on the home screen: "shelves" (a row of books each) or "grid" (cards). */
    var folderView by mutableStateOf(prefs.getString("folderView", "shelves") ?: "shelves")
        private set

    fun updateFolderView(mode: String) {
        folderView = mode; prefs.edit().putString("folderView", mode).apply()
    }

    fun updateTheme(mode: String) {
        themeMode = mode; prefs.edit().putString("theme", mode).apply()
    }

    fun updateReaderTheme(id: String) {
        readerTheme = id; prefs.edit().putString("reader", id).apply()
    }

    fun updateTextSize(size: Int) {
        textSize = size.coerceIn(14, 24); prefs.edit().putInt("textSize", textSize).apply()
    }
}
