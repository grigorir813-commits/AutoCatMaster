package com.autocat.master

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        fun label(value: String, size: Float = 16f): TextView =
            TextView(this).apply { text = value; textSize = size; setPadding(0, 10, 0, 8); content.addView(this) }
        fun button(value: String, action: () -> Unit) {
            content.addView(Button(this).apply {
                text = value
                setOnClickListener { action() }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        fun toggle(key: String, title: String) {
            content.addView(Switch(this).apply {
                text = title
                isChecked = prefs.getBoolean(key, false)
                setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
            })
        }
        fun slider(key: String, title: String, min: Int, max: Int, default: Int, unit: String) {
            val value = label("$title: ${prefs.getInt(key, default)} $unit")
            content.addView(SeekBar(this).apply {
                this.max = max - min
                progress = (prefs.getInt(key, default) - min).coerceIn(0, max - min)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        val actual = progress + min
                        value.text = "$title: $actual $unit"
                        prefs.edit().putInt(key, actual).apply()
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                })
            })
        }

        label("AUTO CAT MASTER", 26f)
        label("Tiga fitur otomatis: beli saat saldo cukup, gabung kucing level sama, dan tutup bubble notifikasi.")
        button("1. AKTIFKAN AKSESIBILITAS") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        button("2. TAMPILKAN TOMBOL MENGAMBANG") {
            val service = BotService.instance
            if (service == null) Toast.makeText(this, "Aktifkan layanan aksesibilitas dahulu", Toast.LENGTH_LONG).show()
            else { service.showButton(); Toast.makeText(this, "Tombol mengambang siap", Toast.LENGTH_SHORT).show() }
        }
        button("STOP AUTO") { BotService.instance?.stop("Dihentikan dari aplikasi") }

        label("3 FITUR OTOMATIS", 18f)
        toggle("buy", "1. AUTO BELI — hanya jika saldo cukup")
        toggle("merge", "2. AUTO GABUNG — level sama, abaikan kucing berasap")
        toggle("okay", "3. AUTO OKE/CLOSE — tutup bubble notifikasi")

        label("KECEPATAN", 18f)
        label("Gabung diprioritaskan sebelum beli. Angka ms lebih kecil berarti lebih cepat.")
        button("GUNAKAN PENGATURAN CEPAT") {
            prefs.edit()
                .putInt("buySpeed", 100)
                .putInt("mergeSpeed", 100)
                .putInt("okaySpeed", 100)
                .putInt("scan", 100)
                .apply()
            recreate()
        }
        slider("mergeSpeed", "Kecepatan AUTO GABUNG", 100, 10000, 100, "ms")
        slider("buySpeed", "Kecepatan AUTO BELI", 100, 10000, 100, "ms")
        slider("okaySpeed", "Kecepatan AUTO OKE/CLOSE", 100, 10000, 100, "ms")
        slider("scan", "Interval pemindaian OCR", 100, 5000, 100, "ms")
        slider("size", "Ukuran tombol mengambang", 40, 110, 60, "dp")
        button("SELESAI / MUAT ULANG MENU") { recreate() }
        setContentView(ScrollView(this).apply { addView(content) })
    }
}
