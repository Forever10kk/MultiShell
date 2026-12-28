package app.multishell.host

import android.app.Activity
import android.app.AppComponentFactory
import android.app.Application
import android.app.Service
import android.content.ServiceConnection
import java.util.concurrent.Executor
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Bundle
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import dalvik.system.DelegateLastClassLoader
import java.io.File

// A runtime process is bound to exactly one signed module for its entire lifetime.
internal object EngineSession {
    const val ACTIVITY = "app.multishell.browser.EngineActivity"
    var module: File? = null
    var profile: String? = null
    fun validProfile(name: String) = name.matches(Regex("shell_[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
    fun root(data: File) = File(data, "no_backup/engines")
    fun active(root: File): File? {
        val marker = File(root, "active")
        if (!marker.isFile || marker.length() !in 1L..64L) return null
        val parts = runCatching { marker.readLines() }.getOrNull() ?: return null
        if (parts.size != 2 || !validProfile(parts[1])) return null
        val key = parts.first()
        if (!key.matches(Regex("[cg][0-9]{3,6}"))) return null
        val dir = File(root, key)
        if (!File(dir, "ready").isFile) return null
        profile = parts[1]
        return dir
    }
}

class EngineFactory : AppComponentFactory() {
    override fun instantiateClassLoader(cl: ClassLoader, aInfo: ApplicationInfo): ClassLoader {
        val process = Application.getProcessName()
        if (process == aInfo.packageName || Process.isIsolated()) return cl
        if (process != aInfo.packageName + ".runtime" && !process.startsWith(aInfo.packageName + ":")) return cl
        val dir = EngineSession.active(EngineSession.root(File(aInfo.dataDir))) ?: return cl
        if (process == aInfo.packageName + ".runtime") {
            // Android may try to restore an old activity after killing its process.
            // Child services can join this launch, but a second browser process cannot.
            // The host removes only this marker when explicitly reopening durable storage.
            val visit = File(dir.parentFile, "data/${EngineSession.profile}")
            if (!runCatching { File(visit, "opened").createNewFile() }.getOrDefault(false)) return cl
        }
        val apk = File(dir, "engine.apk")
        check(!apk.canWrite() && apk.isFile)
        EngineSession.module = dir
        Log.i("ShellRuntime", "Loading ${dir.name} for $process")
        return DelegateLastClassLoader(apk.path, File(dir, "lib").path, cl)
    }

    override fun instantiateService(cl: ClassLoader, className: String, intent: Intent?): Service {
        if (Process.isIsolated() && isRenderer(className)) return RendererService()
        return super.instantiateService(cl, className, intent)
    }

    override fun instantiateActivity(cl: ClassLoader, className: String, intent: Intent?): Activity {
        if (className == EngineSession.ACTIVITY &&
            (EngineSession.module == null || intent?.getStringExtra("engineKey") != EngineSession.module?.name ||
                intent?.getStringExtra("storage") != EngineSession.profile)) {
            return UnavailableActivity()
        }
        // The address bar always belongs to the host. Reusing a module's old
        // activity would reintroduce its keyboard handling for some languages.
        if (className == EngineSession.ACTIVITY) {
            return app.multishell.browser.EngineActivity()
        }
        return super.instantiateActivity(cl, className, intent)
    }
}

class UnavailableActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setResult(RESULT_FIRST_USER)
        finish()
    }
}

class ShellApplication : Application(), Application.ActivityLifecycleCallbacks {
    private var module: File? = null
    private var data: File? = null
    private var overlay: ResourcesLoader? = null
    private var geckoResources: File? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (getProcessName() == packageName) {
            // Select the root before a ContentProvider or a WebViewFeature query can initialize WebView.
            app.multishell.browser.WebEngine.beginProcess()
        }
        val dir = EngineSession.module ?: return
        module = dir
        data = File(dir.parentFile, "data/${requireNotNull(EngineSession.profile)}/${dir.name}").apply { mkdirs() }
        val apk = File(dir, "engine.apk")
        val provider = ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY).use {
            ResourcesProvider.loadFromApk(it)
        }
        val loader = ResourcesLoader().apply { addProvider(provider) }
        val session = File(data, "profile.zip")
        if (session.isFile && !session.canWrite()) {
            ParcelFileDescriptor.open(session, ParcelFileDescriptor.MODE_READ_ONLY).use {
                loader.addProvider(ResourcesProvider.loadFromApk(it))
            }
            if (dir.name.startsWith("g") && java.util.zip.ZipFile(session).use { it.getEntry("assets/omni.ja") != null }) {
                geckoResources = session
            }
        }
        resources.addLoaders(loader)
        overlay = loader
        registerActivityLifecycleCallbacks(this)
    }

    private var renderer: RendererFiles? = null
    override fun onCreate() {
        super.onCreate()
        val dir = module ?: return
        if (dir.name.startsWith("c") && getProcessName() == "$packageName.runtime") {
            renderer = RendererFiles(dir, applicationInfo)
            val sdk = classLoader.loadClass("com.cefrium.Cefrium")
            sdk.methods.find { it.name == "setDataDirectory" }?.invoke(null, getDir("cefrium", MODE_PRIVATE))
            sdk.getMethod("setupProcess", Context::class.java).invoke(null, this)
            if (dir.name == "c15282" || dir.name == "c15498") {
                if (Build.VERSION.SDK_INT >= 37) useJavaRenderers()
                sdk.getMethod("initialize", Context::class.java).invoke(null, this)
            }
        }
    }

    // Android 17 enables JVM-free renderers. Unlike Cefrium 0.21+, 0.8.9
    // and 0.9.4 don't check for NativeOnlySandboxedProcessService0 first.
    // Select the host's isolated Java service before Chromium caches its choice.
    private fun useJavaRenderers() {
        val api = classLoader.loadClass("org.chromium.base.CommandLine")
        if (api.getMethod("isInitialized").invoke(null) != true) {
            api.getMethod("init", Array<String>::class.java).invoke(null, null as Any?)
        }
        val flags = api.getMethod("getInstance").invoke(null)
        api.getMethod("appendSwitchWithValue", String::class.java, String::class.java)
            .invoke(flags, "javaless-renderers", "disabled")
    }

    private fun withEngine(intent: Intent): Intent {
        val target = intent.component ?: return intent
        val server = renderer ?: return intent
        if (target.packageName != packageName || !isRenderer(target.className)) return intent
        Log.i("ShellRuntime", "Binding isolated ${target.className}")
        val service = Intent(intent)
        // Older Cefrium releases use the same service names as Android WebView.
        // Give our renderer its own binding, even while WebView is open in the host.
        val legacy = "org.chromium.content.app.SandboxedProcessService"
        if (target.className.startsWith(legacy)) {
            service.setClassName(packageName, "com.cefrium.ChildServices\$Sandboxed" + target.className.removePrefix(legacy))
        }
        return service.putExtras(Bundle().apply { putBinder(RENDERER_FILES, server) })
    }

    override fun bindIsolatedService(service: Intent, flags: Int, name: String, executor: Executor, conn: ServiceConnection) =
        super.bindIsolatedService(withEngine(service), flags, name, executor, conn)
    override fun bindService(service: Intent, conn: ServiceConnection, flags: Int) =
        super.bindService(withEngine(service), conn, flags)
    override fun bindService(service: Intent, flags: Int, executor: Executor, conn: ServiceConnection) =
        super.bindService(withEngine(service), flags, executor, conn)

    override fun getPackageResourcePath() = geckoResources?.path ?: module?.let { File(it, "engine.apk").path } ?: super.getPackageResourcePath()
    override fun getPackageCodePath() = module?.let { File(it, "engine.apk").path } ?: super.getPackageCodePath()
    override fun getApplicationInfo(): ApplicationInfo {
        val info = super.getApplicationInfo()
        val dir = module ?: return info
        return ApplicationInfo(info).apply {
            sourceDir = File(dir, "engine.apk").path
            publicSourceDir = sourceDir
            nativeLibraryDir = File(dir, "lib").path
            dataDir = requireNotNull(data).path
        }
    }

    override fun getDataDir() = data ?: super.getDataDir()
    override fun getFilesDir(): File = data?.let { File(it, "files").apply { mkdirs() } } ?: super.getFilesDir()
    override fun getCacheDir(): File = data?.let { File(it, "cache").apply { mkdirs() } } ?: super.getCacheDir()
    override fun getDir(name: String, mode: Int): File =
        data?.let {
            require('/' !in name)
            File(it, "app_$name").apply { mkdirs() }
        } ?: super.getDir(name, mode)

    override fun onActivityPreCreated(activity: Activity, state: Bundle?) {
        overlay?.let { activity.resources.addLoaders(it) }
    }
    override fun onActivityCreated(activity: Activity, state: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {
        if (activity.isFinishing && activity.javaClass.name == EngineSession.ACTIVITY) {
            Process.killProcess(Process.myPid())
        }
    }
}
