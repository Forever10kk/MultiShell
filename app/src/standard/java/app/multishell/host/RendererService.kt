package app.multishell.host

import android.app.Service
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Process
import android.system.Os
import android.system.OsConstants
import android.util.Log
import dalvik.system.InMemoryDexClassLoader
import java.io.File
import java.io.DataInputStream
import java.util.zip.ZipFile
import java.nio.ByteBuffer
import java.util.zip.ZipInputStream

private val DEX_NAME = Regex("classes[0-9]*[.]dex")
internal const val RENDERER_FILES = "app.multishell.host.EngineFiles"
internal fun isRenderer(name: String) = name.startsWith("com.cefrium.ChildServices\$Sandboxed") ||
    name.startsWith("org.chromium.content.app.SandboxedProcessService")

// Only issued in explicit binds to our own non-exported, isolated renderer.
// The caller cannot request an arbitrary path or a different engine.
internal class RendererFiles(private val module: File, private val info: ApplicationInfo) : Binder() {
    private val archive = File(module, "engine.apk")
    private val dexSizes by lazy {
        ZipFile(archive).use { zip ->
            zip.entries().asSequence().filter { it.name.matches(DEX_NAME) }.associate { it.name to it.size.toInt() }
        }
    }
    private val library by lazy { libraryArchive() }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code != FIRST_CALL_TRANSACTION || reply == null) return super.onTransact(code, data, reply, flags)
        data.enforceInterface(RENDERER_FILES)
        val lib = library
        reply.writeNoException()
        ParcelFileDescriptor.open(archive, ParcelFileDescriptor.MODE_READ_ONLY).use {
            reply.writeTypedObject(it, 0)
        }
        reply.writeTypedObject(lib, 0)
        reply.writeTypedObject(info, 0)
        reply.writeInt(dexSizes.size)
        dexSizes.forEach { (name, size) ->
            reply.writeString(name)
            reply.writeInt(size)
        }
        return true
    }

    // A single read-only copy is shared by all isolated renderers for this session.
    private fun libraryArchive(): ParcelFileDescriptor {
        val library = File(module, "lib/libcef.so")
        // Linux UAPI constants from linux/memfd.h and linux/fcntl.h.
        val allowSealing = 0x0002
        val addSeals = 1033
        val sealWriteShrinkGrowAndSeal = 0x000f
        val fd = Os.memfd_create("MultiShell renderer library", OsConstants.MFD_CLOEXEC or allowSealing)
        try {
            ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(fd)).use { stream ->
                library.inputStream().use { check(it.copyTo(stream, 256 * 1024) == library.length()) }
            }
            Os.fcntlInt(fd, addSeals, sealWriteShrinkGrowAndSeal)
            return ParcelFileDescriptor.dup(fd)
        } finally { Os.close(fd) }
    }
}

@androidx.annotation.Keep
internal object RendererDescriptor {
    var library: ParcelFileDescriptor? = null
    @JvmStatic fun get(): Int = if (Process.isIsolated()) library?.fd ?: -1 else -1
}

class RendererService : Service() {
    private var delegate: Any? = null
    private var library: ParcelFileDescriptor? = null
    private var runtime: ClassLoader? = null
    override fun getClassLoader(): ClassLoader = runtime ?: super.getClassLoader()

    override fun onBind(intent: Intent): IBinder? {
        check(Process.isIsolated())
        return runCatching {
            val child = delegate ?: createChild(intent).also { delegate = it }
            child.javaClass.getMethod("onBind", Intent::class.java).invoke(child, intent) as IBinder
        }.onFailure { Log.e("ShellRuntime", "Renderer initialization failed", it) }.getOrNull()
    }

    private fun createChild(intent: Intent): Any {
        val server = requireNotNull(intent.extras?.getBinder(RENDERER_FILES))
        val request = Parcel.obtain()
        val reply = Parcel.obtain()
        val apk: ParcelFileDescriptor
        val engineInfo: ApplicationInfo
        val sizes = mutableMapOf<String, Int>()
        try {
            request.writeInterfaceToken(RENDERER_FILES)
            check(server.transact(IBinder.FIRST_CALL_TRANSACTION, request, reply, 0))
            reply.readException()
            apk = requireNotNull(reply.readTypedObject(ParcelFileDescriptor.CREATOR))
            library = requireNotNull(reply.readTypedObject(ParcelFileDescriptor.CREATOR))
            engineInfo = requireNotNull(reply.readTypedObject(ApplicationInfo.CREATOR))
            repeat(reply.readInt().also { require(it in 1..40) }) {
                sizes[requireNotNull(reply.readString())] = reply.readInt().also { require(it in 1..32_000_000) }
            }
        } finally {
            request.recycle()
            reply.recycle()
        }
        val dex = mutableListOf<ByteBuffer>()
        apk.use {
            val provider = ResourcesProvider.loadFromApk(it)
            val overlay = ResourcesLoader().apply { addProvider(provider) }
            application.resources.addLoaders(overlay)
            resources.addLoaders(overlay)
            ZipInputStream(ParcelFileDescriptor.AutoCloseInputStream(it.dup()).buffered()).use { stream ->
                // Stop at the last DEX entry instead of inflating libcef a second time.
                val bytes = DataInputStream(stream)
                while (sizes.isNotEmpty()) {
                    val entry = requireNotNull(stream.nextEntry)
                    val length = sizes.remove(entry.name) ?: continue
                    val code = ByteArray(length)
                    bytes.readFully(code)
                    check(stream.read() == -1)
                    dex.add(ByteBuffer.wrap(code))
                }
            }
        }
        RendererDescriptor.library = library
        val loader = InMemoryDexClassLoader(dex.toTypedArray(), applicationInfo.nativeLibraryDir, super.getClassLoader())
        val libraries = loader.loadClass("org.chromium.build.NativeLibraries").getField("LIBRARIES")
        check((libraries.get(null) as Array<*>).toList() == listOf("cef"))
        libraries.set(null, arrayOf("msrenderer", "msbindings"))
        runtime = loader
        val context = object : ContextWrapper(application) {
            override fun getClassLoader() = loader
            override fun getApplicationInfo() = engineInfo
            override fun getApplicationContext() = this
        }
        val factory = loader.loadClass("org.chromium.content_public.app.ChildProcessServiceFactory")
        val service = requireNotNull(factory.getMethod("create", Service::class.java, Context::class.java)
            .invoke(null, this, context))
        service.javaClass.getMethod("onCreate").invoke(service)
        Log.i("ShellRuntime", "Bound isolated renderer")
        return service
    }

    override fun onDestroy() {
        delegate?.let { it.javaClass.getMethod("onDestroy").invoke(it) }
        library?.close()
        super.onDestroy()
    }
}
