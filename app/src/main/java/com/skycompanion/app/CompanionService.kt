package com.skycompanion.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.os.IBinder
import android.speech.tts.TextToSpeech
import java.io.DataInputStream
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

class CompanionService : Service() {
    @Volatile private var running = false
    @Volatile private var voiceReady = false
    private var worker: Thread? = null
    private lateinit var voice: TextToSpeech

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel("companion", "Companion", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        voice = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                voice.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                voiceReady = true
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification("Looking for Infinite Flight..."))
        if (!running) {
            running = true
            worker = thread { watch() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        worker?.interrupt()
        voice.shutdown()
        super.onDestroy()
    }

    private fun notification(message: String): Notification =
        Notification.Builder(this, "companion")
            .setContentTitle("Sky Companion")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

    private fun show(message: String) {
        if (running) {
            getSystemService(NotificationManager::class.java).notify(1, notification(message))
        }
    }

    /** This phone first, then its Wi-Fi addresses in case the game ignores 127.0.0.1. */
    private fun addresses(): List<String> {
        val own = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .filter { it is Inet4Address && !it.isLoopbackAddress }
                .mapNotNull { it.hostAddress }
        }.getOrDefault(emptyList())
        return listOf("127.0.0.1") + own
    }

    /** One open connection to the game. */
    private class Link(host: String) {
        private val socket = Socket()
        private val input: DataInputStream
        val manifest: String
        private val entries: Map<String, Pair<Int, Int>>

        init {
            try {
                socket.connect(InetSocketAddress(host, 10112), 2000)
                socket.soTimeout = 5000
                input = DataInputStream(socket.getInputStream())
                send(-1)
                int() // echoed id
                int() // total data length
                manifest = String(bytes(int()), Charsets.UTF_8)
                entries = manifest.lines().mapNotNull { line ->
                    val parts = line.trim().split(",", limit = 3)
                    val id = parts[0].toIntOrNull()
                    val type = parts.getOrNull(1)?.toIntOrNull()
                    if (parts.size == 3 && id != null && type != null) parts[2] to (id to type) else null
                }.toMap()
            } catch (e: Exception) {
                socket.close()
                throw e
            }
        }

        private fun send(id: Int) {
            val request = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN).putInt(id).put(0.toByte())
            socket.getOutputStream().write(request.array())
        }

        private fun int() = Integer.reverseBytes(input.readInt())

        private fun bytes(length: Int): ByteArray {
            require(length in 0..5_000_000) { "Unexpected reply" }
            return ByteArray(length).also { input.readFully(it) }
        }

        /** Returns null if this aircraft does not have the value. */
        fun read(name: String): Any? {
            val (id, type) = entries[name] ?: return null
            send(id)
            require(int() == id) { "Out of step" }
            val data = ByteBuffer.wrap(bytes(int())).order(ByteOrder.LITTLE_ENDIAN)
            return when (type) {
                0 -> data.get().toInt() != 0
                1 -> data.int
                2 -> data.float.toDouble()
                3 -> data.double
                4 -> { val text = ByteArray(data.int); data.get(text); String(text, Charsets.UTF_8) }
                5 -> data.long
                else -> null
            }
        }

        fun close() = socket.close()
    }

    private fun connect(): Link? {
        for (host in addresses()) {
            val link = runCatching { Link(host) }.getOrNull()
            if (link != null) return link
        }
        return null
    }

    private fun say(key: String) {
        if (voiceReady && running) {
            voice.speak(Phrases.pick(key), TextToSpeech.QUEUE_ADD, null, key)
        }
    }

    private fun watch() {
        val flight = Flight(::say)
        while (running) {
            val link = connect()
            try {
                if (link == null) {
                    show("Looking for Infinite Flight...")
                } else if (!link.manifest.contains("aircraft/0/")) {
                    show("Connected. Waiting for a flight...")
                    flight.reset()
                } else {
                    File(filesDir, "manifest.txt").writeText(link.manifest)
                    // Reconnect every 30 seconds in case the aircraft changed.
                    val until = System.currentTimeMillis() + 30_000
                    while (running && voiceReady && System.currentTimeMillis() < until) {
                        show(flight.update(link::read))
                        link.read("infiniteflight/nearest_airplanes")?.let {
                            File(filesDir, "traffic.txt").writeText(it.toString())
                        }
                        Thread.sleep(1000)
                    }
                }
                if (link == null || !voiceReady || !link.manifest.contains("aircraft/0/")) {
                    Thread.sleep(3000)
                }
            } catch (e: InterruptedException) {
                return
            } catch (e: Exception) {
                show("Reconnecting...")
                try { Thread.sleep(2000) } catch (i: InterruptedException) { return }
            } finally {
                link?.close()
            }
        }
    }
}
