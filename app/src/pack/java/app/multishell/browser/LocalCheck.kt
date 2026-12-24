package app.multishell.browser

import android.content.Context
import androidx.core.content.edit
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.util.UUID
import kotlin.concurrent.thread

/** A loopback-only origin for the engine self-check. It never serves private settings or files. */
internal class LocalCheck(context: Context, english: Boolean, engineName: String) : Closeable {
    private val prefs = context.getSharedPreferences("check-origin", Context.MODE_PRIVATE)
    private val server = run {
        val host = InetAddress.getByName("127.0.0.1")
        val port = prefs.getInt("port", 0)
        runCatching { ServerSocket(port, 4, host) }.getOrElse { ServerSocket(0, 4, host) }
    }
    private val path = "/" + UUID.randomUUID()
    val url = "http://127.0.0.1:" + server.localPort + path
    private val page = context.assets.open("check.html").bufferedReader().use { it.readText() }
        .replace("/*WEBVIEW*/null", org.json.JSONObject.quote(engineName))
        .replace("/*ENGLISH*/false", english.toString()).toByteArray()

    init {
        prefs.edit { putInt("port", server.localPort) }
        thread(name = "MultiShell local check", isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                runCatching {
                    socket.use { client ->
                        client.soTimeout = 1200
                        val reader = client.getInputStream().bufferedReader(Charsets.US_ASCII)
                        val request = reader.readLine()
                        if (request != "GET $path HTTP/1.1") return@use
                        var host = false
                        var total = 0
                        while (total < 16384) {
                            val line = reader.readLine() ?: return@use
                            if (line.isEmpty()) break
                            if (line.equals("Host: 127.0.0.1:" + server.localPort, true)) host = true
                            total += line.length
                        }
                        if (!host || total >= 16384) return@use
                        val header = listOf("HTTP/1.1 200 OK", "Content-Type: text/html; charset=utf-8",
                            "Content-Length: " + page.size, "Cache-Control: no-store", "Connection: close",
                            "Referrer-Policy: no-referrer", "X-Frame-Options: DENY",
                            "Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; frame-ancestors 'none'",
                            "", "").joinToString("\r\n")
                        client.getOutputStream().apply {
                            write(header.toByteArray())
                            write(page)
                            flush()
                        }
                    }
                }
            }
        }
    }
    override fun close() = server.close()
}
