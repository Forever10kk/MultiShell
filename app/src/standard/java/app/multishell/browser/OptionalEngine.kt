package app.multishell.browser

import android.content.Context

@Suppress("UNUSED_PARAMETER")
object OptionalEngine {
    val available = false
    fun clear(context: Context, id: String) {}
    fun create(context: Context, profile: Profile, english: Boolean, events: TabEvents): EngineTab =
        error("Gecko package required")
}
