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

    fun forwardIfRunning(arguments: List<String>): Boolean {
        if (instanceLock != null) return false
        repeat(FORWARD_RETRIES) {
            val port = preferences.getInt(PORT_KEY, -1)
            val serverNonce = preferences.get(NONCE_KEY, null)
            if (port > 0 && serverNonce != null) {
                try {
                    Socket(InetAddress.getLoopbackAddress(), port).use { socket ->
                        PrintWriter(socket.getOutputStream().writer(Charsets.UTF_8), true).use { writer ->
                            writer.println(serverNonce)
                            if (arguments.isEmpty()) writer.println(FOCUS_MESSAGE)
                            arguments.filter { it.length <= MAX_MESSAGE_LENGTH }.forEach(writer::println)
                        }
                    }
                    return true
                } catch (_: Exception) {
                    // The primary process may still be starting.
                }
            }
            Thread.sleep(FORWARD_RETRY_DELAY_MS)
        }
        return true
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

    companion object {
        const val FOCUS_MESSAGE = "__FOCUS__"
        private const val MAX_MESSAGE_LENGTH = 32_768
        private const val FORWARD_RETRIES = 20
        private const val FORWARD_RETRY_DELAY_MS = 100L
        private const val PORT_KEY = "ipc.port"
        private const val NONCE_KEY = "ipc.nonce"
    }
}
