package com.example.kana_pairs.domain

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Tiny length-prefixed JSON exchange over plain TCP. One round trip per sync:
 * client sends its snapshot, server replies with its own (pre-merge) snapshot
 * and merges the client's; the client then merges the reply. Both converge.
 */

private const val MAX_FRAME = 32 * 1024 * 1024

fun readFrame(input: DataInputStream): String {
    val len = input.readInt()
    require(len in 1..MAX_FRAME) { "Bad frame length $len" }
    val buf = ByteArray(len)
    input.readFully(buf)
    return String(buf, Charsets.UTF_8)
}

fun writeFrame(out: DataOutputStream, payload: String) {
    val bytes = payload.toByteArray(Charsets.UTF_8)
    out.writeInt(bytes.size)
    out.write(bytes)
    out.flush()
}

/** Client side: one blocking round trip. Call off the main thread. */
fun syncExchange(host: String, port: Int, payload: String, timeoutMs: Int = 10_000): String {
    Socket().use { socket ->
        socket.connect(InetSocketAddress(host, port), timeoutMs)
        socket.soTimeout = timeoutMs
        val out = DataOutputStream(socket.getOutputStream().buffered())
        val input = DataInputStream(socket.getInputStream().buffered())
        writeFrame(out, payload)
        return readFrame(input)
    }
}

/** Server side: accepts connections while running; [onExchange] maps the remote snapshot JSON to our reply JSON. */
class SyncServer(private val onExchange: (String) -> String) {

    @Volatile
    private var serverSocket: ServerSocket? = null

    val port: Int get() = serverSocket?.localPort ?: -1
    val running: Boolean get() = serverSocket?.isClosed == false

    /** Binds to [preferredPort], or any free port if taken. Returns the bound port. */
    fun start(preferredPort: Int = SYNC_DEFAULT_PORT): Int {
        stop()
        val socket = runCatching { ServerSocket(preferredPort) }.getOrElse { ServerSocket(0) }
        serverSocket = socket
        thread(isDaemon = true, name = "kana-sync-server") {
            while (!socket.isClosed) {
                val conn = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { handle(conn) }
            }
        }
        return socket.localPort
    }

    private fun handle(conn: Socket) {
        runCatching {
            conn.use {
                it.soTimeout = 15_000
                val input = DataInputStream(it.getInputStream().buffered())
                val out = DataOutputStream(it.getOutputStream().buffered())
                val remote = readFrame(input)
                writeFrame(out, onExchange(remote))
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }
}

/**
 * Best-guess LAN IPv4 of this device, for showing "connect to me at …".
 * Skips container/VPN bridges (docker0, veth, tun…) and prefers home-router
 * ranges, so we don't advertise a Docker address nobody can reach.
 */
fun localIpv4(): String? =
    runCatching {
        val virtualPrefixes = listOf("docker", "br-", "veth", "virbr", "tun", "tap", "vnet", "zt")
        val candidates = NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .filterNot { nic -> virtualPrefixes.any { nic.name.startsWith(it) } }
            .flatMap { it.inetAddresses.asSequence() }
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }
            .toList()
        candidates.firstOrNull { it.startsWith("192.168.") }
            ?: candidates.firstOrNull { it.startsWith("10.") }
            ?: candidates.firstOrNull()
    }.getOrNull()
