package dev.kryvanta.suite

import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Minimal HTTP/1.1 server for tests; android.jar hides com.sun.net.httpserver from unit tests. */
class TestHttpServer : Closeable {
    class Request(val method: String, val path: String)
    class Response(val code: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap())

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val routes = mutableMapOf<String, (Request) -> Response>()
    val base = "http://127.0.0.1:${socket.localPort}"

    init {
        thread(isDaemon = true, name = "test-http") {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { serve(client) }
            }
        }
    }

    fun route(path: String, handler: (Request) -> Response) { routes[path] = handler }

    private fun serve(client: Socket) = client.use {
        val reader = it.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val (method, path) = reader.readLine().split(' ')
        while (reader.readLine().orEmpty().isNotEmpty()) Unit
        val response = routes[path]?.invoke(Request(method, path)) ?: Response(404)
        val head = buildString {
            append("HTTP/1.1 ${response.code} X\r\n")
            response.headers.forEach { (k, v) -> append("$k: $v\r\n") }
            append("Content-Length: ${response.body.size}\r\nConnection: close\r\n\r\n")
        }
        val out = it.getOutputStream()
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        if (method != "HEAD") out.write(response.body)
        out.flush()
    }

    override fun close() = socket.close()
}
