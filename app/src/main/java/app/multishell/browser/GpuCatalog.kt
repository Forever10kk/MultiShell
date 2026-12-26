package app.multishell.browser

/** Display labels for testing WebGL metadata. They do not select native drivers. */
object GpuCatalog {
    val models: Map<String, List<String>> = linkedMapOf(
        "Qualcomm" to listOf(750, 740, 730, 720, 710, 660, 650, 640, 630, 620, 618, 610).map { "Adreno (TM) $it" },
        "ARM" to listOf("Mali-G715", "Mali-G720", "Mali-G710", "Mali-G610", "Mali-G78",
            "Mali-G77", "Mali-G76", "Mali-G72", "Mali-G68", "Mali-G57", "Mali-G52", "Mali-G51"),
        "Apple Inc." to listOf("Apple GPU", "Apple M1", "Apple M1 Pro", "Apple M1 Max", "Apple M2",
            "Apple M2 Pro", "Apple M2 Max", "Apple M3", "Apple M3 Pro", "Apple M3 Max", "Apple M4", "Apple M4 Pro"),
        "Intel" to listOf("Iris(R) Xe Graphics", "Iris(R) Plus Graphics", "Arc(TM) A750 Graphics",
            "Arc(TM) A770 Graphics", "UHD Graphics 770", "UHD Graphics 750", "UHD Graphics 730",
            "UHD Graphics 630", "UHD Graphics 620", "HD Graphics 630", "HD Graphics 620", "HD Graphics 520").map { "Intel(R) $it" },
        "AMD" to listOf("Graphics", "780M", "680M", "Vega 8 Graphics", "RX 580", "RX 5500 XT", "RX 5700 XT",
            "RX 6600", "RX 6700 XT", "RX 6800 XT", "RX 7600", "RX 7800 XT", "RX 7900 XTX").map { "AMD Radeon $it" },
        "NVIDIA Corporation" to listOf("RTX 3060", "RTX 4090", "RTX 4080", "RTX 4070", "RTX 4060",
            "RTX 3090", "RTX 3080", "RTX 3070", "RTX 3050", "RTX 2080", "RTX 2070", "RTX 2060",
            "GTX 1660 Ti", "GTX 1650", "GTX 1080", "GTX 1060", "GTX 1050 Ti").map { "NVIDIA GeForce $it" },
        "Imagination Technologies" to listOf("PowerVR Rogue GE8320", "PowerVR Rogue GE8300",
            "PowerVR Rogue GE8100", "PowerVR Rogue GX6250", "PowerVR Rogue G6430"),
        "Samsung" to listOf("Samsung Xclipse 920", "Samsung Xclipse 940")
    )

    fun select(env: Environment, vendor: String, renderer: String? = null): Environment {
        val options = models.getValue(vendor)
        require(renderer == null || renderer in options)
        val model = renderer ?: env.renderer.takeIf { env.vendor == vendor && it in options } ?: options.first()
        return env.copy(graphics = Graphics.CUSTOM, vendor = vendor, renderer = model)
    }

    fun enable(env: Environment): Environment {
        if (env.vendor.isNotBlank() && env.renderer.isNotBlank()) return env.copy(graphics = Graphics.CUSTOM)
        return select(env, when (env.platform) {
            Platform.MAC, Platform.IOS -> "Apple Inc."
            Platform.WINDOWS, Platform.LINUX -> "Intel"
            else -> "Qualcomm"
        })
    }
}
