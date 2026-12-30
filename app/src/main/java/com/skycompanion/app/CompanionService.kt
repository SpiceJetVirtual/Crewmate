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

    private fun readManifest(host: String): String =
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, 10112), 2000)
            socket.soTimeout = 5000
            val request = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(-1).put(0.toByte())
            socket.getOutputStream().write(request.array())
            val input = DataInputStream(socket.getInputStream())
            fun int() = Integer.reverseBytes(input.readInt())
            int() // echoed id
            int() // total data length
            val length = int()
            require(length in 1..5_000_000) { "Unexpected reply" }
            val bytes = ByteArray(length)
            input.readFully(bytes)
            String(bytes, Charsets.UTF_8)
        }

    private fun watch() {
        var greeted = false
        while (running) {
            var manifest: String? = null
            for (host in addresses()) {
                manifest = runCatching { readManifest(host) }.getOrNull()
                if (manifest != null) break
            }
            val found = manifest
            if (found == null) {
                show("Looking for Infinite Flight...")
            } else if (!found.contains("aircraft/0")) {
                show("Connected. Waiting for a flight...")
            } else {
                File(filesDir, "manifest.txt").writeText(found)
                show("Connected to your flight")
                if (!greeted && voiceReady) {
                    voice.speak("Welcome aboard, Captain.", TextToSpeech.QUEUE_FLUSH, null, "welcome")
                    greeted = true
                }
            }
            try {
                Thread.sleep(5000)
            } catch (e: InterruptedException) {
                return
            }
        }
    }
}
