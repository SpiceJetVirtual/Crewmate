package com.skycompanion.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(48, 48, 48, 48)
        }
        layout.addView(TextView(this).apply {
            text = "1. In Infinite Flight, turn on Infinite Flight Connect.\n" +
                "2. Tap Start here.\n3. Open Infinite Flight and start a flight."
            textSize = 18f
        })
        fun button(label: String, action: () -> Unit) {
            layout.addView(Button(this).apply {
                text = label
                setOnClickListener { action() }
            })
        }
        button("Start") {
            startForegroundService(Intent(this, CompanionService::class.java))
        }
        button("Stop") { stopService(Intent(this, CompanionService::class.java)) }
        button("Share control list") { shareControlList() }
        setContentView(layout)
    }

    private fun shareControlList() {
        val file = File(filesDir, "manifest.txt")
        if (!file.exists()) {
            Toast.makeText(this, "Connect to a flight first", Toast.LENGTH_LONG).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, file.readText().take(100_000))
        }
        startActivity(Intent.createChooser(send, "Share control list"))
    }
}
