package app.multishell.browser

import android.content.Context
import app.multishell.gecko.GeckoProvider

object OptionalEngine {
    val available = true
    private val provider = GeckoProvider()
    fun clear(context: Context, id: String) = provider.clear(context, id)
    fun create(context: Context, profile: Profile, english: Boolean, events: TabEvents): EngineTab =
        provider.create(context, profile, english, events)
}
