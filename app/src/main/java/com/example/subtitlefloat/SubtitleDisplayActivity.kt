package com.example.subtitlefloat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class SubtitleDisplayActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_subtitle)

        val text = intent.getStringExtra("subtitle") ?: "（空）"
        val tv = findViewById<TextView>(R.id.subtitleText)
        tv.text = text

        findViewById<Button>(R.id.copyBtn).setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("subtitle", text))
            Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.closeBtn).setOnClickListener { finish() }
    }
}
