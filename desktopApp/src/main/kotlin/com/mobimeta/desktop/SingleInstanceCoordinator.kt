package com.mobimeta.desktop

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.prefs.Preferences

class SingleInstanceCoordinator {
    private val preferences = Preferences.userRoot().node("com.remeta.desktop")
    private val nonce = UUID.randomUUID().toString()
    private val lockFile = File(System.getProperty("user.home"), ".remeta/single-instance.lock").apply {
        parentFile.mkdirs()
    }
    private val lockChannel = RandomAccessFile(lockFile, "rw").channel
    private val instanceLock: FileLock? = try {
        lockChannel.tryLock()
    } catch (_: OverlappingFileLockException) {
        null
    }
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "remeta-single-instance").apply { isDaemon = true }
    }
    private var server: ServerSocket? = null

    /**
     * Returns true only when the running instance acknowledged the hand-off.
     * When delivery cannot be confirmed (primary still starting, hung, or a
     * message is too long to forward), returns false so this process opens
     * its own window instead of silently dropping the requested files.
     */
    fun forwardIfRunning(arguments: List<String>): Boolean {
        if (instanceLock != null) return false
        if (arguments.any { it.length > MAX_MESSAGE_LENGTH }) return false
        repeat(FORWARD_RETRIES) {
            val port = preferences.getInt(PORT_KEY, -1)
            val serverNonce = preferences.get(NONCE_KEY, null)
            if (port > 0 && serverNonce != null) {
                try {
                    Socket(InetAddress.getLoopbackAddress(), port).use { socket ->
                        socket.soTimeout = ACK_TIMEOUT_MS
                        PrintWriter(socket.getOutputStream().writer(Charsets.UTF_8), true).use { writer ->
                            writer.println(serverNonce)
                            if (arguments.isEmpty()) writer.println(FOCUS_MESSAGE)
                            arguments.forEach(writer::println)
                            writer.flush()
                            socket.shutdownOutput()
                            val ack = BufferedReader(
                                InputStreamReader(socket.getInputStream(), Charsets.UTF_8),
                            ).readLine()
                            if (ack == ACK_MESSAGE) return true
                        }
                    }
                } catch (_: Exception) {
                    // The primary process may still be starting.
                }
            }
            Thread.sleep(FORWARD_RETRY_DELAY_MS)
        }
        return false
    }

    fun start(onMessage: (String) -> Unit) {
        if (instanceLock == null || server != null) return
        server = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
        preferences.putInt(PORT_KEY, server!!.localPort)
        preferences.put(NONCE_KEY, nonce)
        preferences.flush()
        executor.execute {
            while (!server!!.isClosed) {
                try {
                    server!!.accept().use { socket ->
                        socket.soTimeout = 2_000
                        BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8)).use { reader ->
                            if (reader.readLine() != nonce) return@use
                            reader.lineSequence()
                                .filter { it.length <= MAX_MESSAGE_LENGTH }
                                .forEach(onMessage)
                            PrintWriter(socket.getOutputStream().writer(Charsets.UTF_8), true)
                                .println(ACK_MESSAGE)
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: SocketException) {
                    break
                }
            }
        }
    }

    fun close() {
        server?.close()
        if (instanceLock != null) {
            preferences.remove(PORT_KEY)
            preferences.remove(NONCE_KEY)
            preferences.flush()
            instanceLock.release()
        }
        lockChannel.close()
        executor.shutdownNow()
    }

    data class OpenMessage(val path: String, val safeMode: Boolean)

    companion object {
        const val FOCUS_MESSAGE = "__FOCUS__"
        private const val ACK_MESSAGE = "__ACK__"
        private const val SAFE_PREFIX = "__SAFE__\t"
        private const val MAX_MESSAGE_LENGTH = 32_768
        // The primary may still be starting its UI; wait up to ~10 seconds
        // for it to acknowledge before opening a second window.
        private const val FORWARD_RETRIES = 100
        private const val FORWARD_RETRY_DELAY_MS = 100L
        private const val ACK_TIMEOUT_MS = 2_000
        private const val PORT_KEY = "ipc.port"
        private const val NONCE_KEY = "ipc.nonce"

        fun encodeOpenMessage(path: String, safeMode: Boolean): String =
            if (safeMode) SAFE_PREFIX + path else path

        fun decodeOpenMessage(message: String): OpenMessage =
            if (message.startsWith(SAFE_PREFIX)) {
                OpenMessage(message.removePrefix(SAFE_PREFIX), safeMode = true)
            } else {
                OpenMessage(message, safeMode = false)
            }
    }
}
