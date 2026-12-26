package app.multishell.browser

import android.view.View

interface EngineTab {
    val view: View
    fun load(url: String)
    fun back()
    fun forward()
    fun reload()
    fun active(visible: Boolean)
    fun close()
}

class TabEvents(
    val address: (String) -> Unit,
    val progress: (Int) -> Unit,
    val history: (Boolean, Boolean) -> Unit,
    val error: (Boolean) -> Unit,
    val title: (String) -> Unit = {}
)

interface EngineProvider {
    fun create(context: android.content.Context, profile: Profile, english: Boolean, events: TabEvents): EngineTab
}
