package app.multishell.browser

import android.content.Context
import android.view.View
import dalvik.system.PathClassLoader
import java.lang.reflect.Proxy
import org.json.JSONObject

/**
 * Earlier engine packages shipped with a two-language activity. For other
 * locales the host renders its own Compose UI around the same engine view.
 */
object OptionalEngine {
    val available = false
    fun clear(context: Context, id: String) = EngineStorage.clear(context, id)
    private var gecko: EngineProvider? = null
    fun create(context: Context, profile: Profile, english: Boolean, events: TabEvents): EngineTab {
        val sdk = context.applicationContext.classLoader
        if (profile.env.channel.family == Family.CHROMIUM) {
            return ChromiumBridge(sdk, context, profile, english, events)
        }
        check(profile.env.channel.family == Family.FIREFOX)
        val provider = gecko ?: run {
            // Only the small adapter resolves GeckoView symbols from the selected SDK.
            // The app UI, profile, Kotlin and Compose use the original host loader.
            val host = EngineProvider::class.java.classLoader
            val apk = context.packageManager.getApplicationInfo(context.packageName, 0).sourceDir
            val loader = object : PathClassLoader(apk, host) {
                override fun loadClass(name: String, resolve: Boolean): Class<*> = when {
                    name.startsWith("org.mozilla.") -> sdk.loadClass(name)
                    name.startsWith("app.multishell.gecko.") -> findLoadedClass(name) ?: findClass(name)
                    else -> super.loadClass(name, resolve)
                }
            }
            (loader.loadClass("app.multishell.gecko.GeckoProvider")
                .getConstructor().newInstance() as EngineProvider).also { gecko = it }
        }
        return provider.create(context, profile, english, events)
    }
}

// Chromium packs retain the version-specific unminified Kotlin adapter. Bridge
// only the typed profile and event callbacks, never a web-supplied class name.
private class ChromiumBridge(
    loader: ClassLoader, context: Context, profile: Profile, english: Boolean, events: TabEvents
) : EngineTab {
    private val tab: Any
    private val methods = loader.loadClass("app.multishell.browser.EngineTab").methods.associateBy { it.name }
    init {
        fun type(name: String) = loader.loadClass("app.multishell.browser.$name")
        val companion = type("Profile").getField("Companion").get(null)!!
        val nativeProfile = companion.javaClass.getMethod("fromJson", JSONObject::class.java)
            .invoke(companion, JSONObject(SessionResources.forAdapter(profile)))
        val constructor = type("TabEvents").constructors.single { it.parameterCount == 5 }
        val unit = loader.loadClass("kotlin.Unit").getField("INSTANCE").get(null)
        val args = constructor.parameterTypes.mapIndexed { index, cls ->
            Proxy.newProxyInstance(loader, arrayOf(cls)) { proxy, method, params ->
                when (method.name) {
                    "toString" -> "TabEvents[$index]"
                    "equals" -> proxy === params!![0]
                    "hashCode" -> System.identityHashCode(proxy)
                    "invoke" -> {
                        val values = requireNotNull(params)
                        when (index) {
                            0 -> events.address(values[0] as String)
                            1 -> events.progress(values[0] as Int)
                            2 -> events.history(values[0] as Boolean, values[1] as Boolean)
                            3 -> events.error(values[0] as Boolean)
                            4 -> events.title(values[0] as String)
                        }
                        unit
                    }
                    else -> null
                }
            }
        }
        val target = type("OptionalEngine").getField("INSTANCE").get(null)
        tab = requireNotNull(type("OptionalEngine").getMethod("create", Context::class.java, type("Profile"),
            Boolean::class.javaPrimitiveType, type("TabEvents")).invoke(target, context, nativeProfile,
                english, constructor.newInstance(*args.toTypedArray())))
    }
    override val view get() = methods.getValue("getView").invoke(tab) as View
    override fun load(url: String) { methods.getValue("load").invoke(tab, url) }
    override fun back() { methods.getValue("back").invoke(tab) }
    override fun forward() { methods.getValue("forward").invoke(tab) }
    override fun reload() { methods.getValue("reload").invoke(tab) }
    override fun active(visible: Boolean) { methods.getValue("active").invoke(tab, visible) }
    override fun close() { methods.getValue("close").invoke(tab) }
}
