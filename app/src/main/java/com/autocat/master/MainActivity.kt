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
                        if (key == "size") BotService.instance?.resizeButton()
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                })
            })
        }

        label("AUTO CAT MASTER", 26f)
        label("Aktifkan layanan aksesibilitas, buka game, lalu gunakan tombol FASKY-style mengambang ▶.")
        button("1. AKTIFKAN AKSESIBILITAS") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        button("2. TAMPILKAN TOMBOL MENGAMBANG") {
            val service = BotService.instance
            if (service == null) Toast.makeText(this, "Aktifkan layanan aksesibilitas dahulu", Toast.LENGTH_LONG).show()
            else { service.showButton(); Toast.makeText(this, "Tombol mengambang siap", Toast.LENGTH_SHORT).show() }
        }
        button("STOP AUTO") { BotService.instance?.stop("Dihentikan dari aplikasi") }

        label("FITUR OTOMATIS", 18f)
        toggle("buy", "AUTO BUY — beli jika koin mencukupi")
        toggle("merge", "AUTO MERGE — gabungkan kucing level sama")
        toggle("money", "AUTO MONEY — klik titik uang pilihan")
        toggle("upgrade", "AUTO UPGRADE — ketuk pasangan untuk upgrade")

        label("PENGATURAN KECEPATAN", 18f)
        label("Atur jeda setiap fitur secara terpisah. Angka ms lebih kecil berarti lebih cepat. Disarankan mulai dari 1.000–2.000 ms agar sentuhan tidak bertumpuk.")
        slider("click", "Kecepatan AUTO MONEY (jeda klik)", 150, 5000, 500, "ms")
        slider("buySpeed", "Kecepatan AUTO BUY (jeda beli)", 500, 10000, 1500, "ms")
        slider("mergeSpeed", "Kecepatan AUTO MERGE (jeda gabung)", 500, 10000, 1000, "ms")
        slider("upgradeSpeed", "Kecepatan AUTO UPGRADE (jeda upgrade)", 500, 10000, 1200, "ms")
        slider("okaySpeed", "Kecepatan AUTO OKE (jeda konfirmasi)", 500, 10000, 1200, "ms")
        label("PENGATURAN PEMINDAIAN", 18f)
        slider("scan", "Interval pemindaian OCR", 500, 5000, 1000, "ms")
        slider("size", "Ukuran tombol mengambang", 40, 110, 60, "dp")
        button("PILIH ULANG TITIK AUTO MONEY") {
            BotService.instance?.chooseMoneyPoint()
                ?: Toast.makeText(this, "Aktifkan layanan dahulu", Toast.LENGTH_SHORT).show()
        }
        label("Cara pakai: aktifkan layanan → tampilkan tombol → buka game → tekan ▶. Tahan tombol ▶ sekitar 0,7 detik untuk memilih titik uang. Tekan ■ untuk berhenti.")
        setContentView(ScrollView(this).apply { addView(content) })
    }
}
