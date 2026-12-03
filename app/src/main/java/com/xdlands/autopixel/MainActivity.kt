package com.xdlands.autopixel

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private var originalBitmap: Bitmap? = null
    private lateinit var imgOriginal: ImageView
    private lateinit var imgQuantized: ImageView
    private lateinit var txtStats: TextView
    private lateinit var spinnerSize: Spinner
    private lateinit var spinnerLevel: Spinner
    private lateinit var spinnerSampling: Spinner
    private lateinit var spinnerCrop: Spinner
    private lateinit var seekDither: SeekBar
    private lateinit var txtDitherVal: TextView
    private lateinit var seekSpeed: SeekBar
    private lateinit var txtSpeedVal: TextView

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { loadImageFromUri(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F5EFEB"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 48)
        }
        scroll.addView(root)

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#4A2E1B"))
            setPadding(32, 28, 32, 28)
        }
        header.addView(TextView(this).apply {
            text = "🎨 AutoPixel Studio v1.1 (Android)"
            setTextColor(Color.parseColor("#F5EFEB"))
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })
        header.addView(TextView(this).apply {
            text = "Durango: Wild Lands Signboard Auto-Painter • Free Pioneer Tool"
            setTextColor(Color.parseColor("#DFCEBD"))
            textSize = 12f
        })
        root.addView(header)

        // Image Picker Button
        val btnPick = makeButton("📂 PILIH GAMBAR DARI GALERI", "#8C4A20") {
            pickImageLauncher.launch("image/*")
        }
        root.addView(btnPick)

        // Dual Preview Box
        val previewRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 8)
        }
        imgOriginal = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(340, 340).apply { setMargins(8, 0, 8, 0) }
            setBackgroundColor(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        imgQuantized = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(340, 340).apply { setMargins(8, 0, 8, 0) }
            setBackgroundColor(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        previewRow.addView(imgOriginal)
        previewRow.addView(imgQuantized)
        root.addView(previewRow)

        txtStats = TextView(this).apply {
            text = "Belum ada gambar dipilih"
            setTextColor(Color.parseColor("#6B5446"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 16)
        }
        root.addView(txtStats)

        // Blueprint Copy / Import Buttons
        val bpRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnCopyBp = Button(this).apply {
            text = "📋 Copy Blueprint (RLE)"
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, 6, 0) }
            setOnClickListener { copyBlueprint() }
        }
        val btnImportBp = Button(this).apply {
            text = "📥 Import Blueprint"
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(6, 0, 0, 0) }
            setOnClickListener { showImportDialog() }
        }
        bpRow.addView(btnCopyBp)
        bpRow.addView(btnImportBp)
        root.addView(bpRow)

        // Settings Controls
        root.addView(makeLabel("Ukuran Kanvas Signboard:"))
        spinnerSize = makeSpinner(listOf("32x32 Pixel (Standar)", "16x16 Pixel (Kecil)")) { reprocess() }
        root.addView(spinnerSize)

        root.addView(makeLabel("Level Warna Durango:"))
        spinnerLevel = makeSpinner(listOf(
            "Level 1 — 20 Warna",
            "Level 2 — 30 Warna",
            "Level 3 — 40 Warna",
            "Level 4 — 50 Warna (Standar)",
            "Level 5 — 60 Warna (Full)"
        ), defaultIdx = 3) { reprocess() }
        root.addView(spinnerLevel)

        root.addView(makeLabel("Metode Sampling / Dithering:"))
        spinnerSampling = makeSpinner(listOf(
            "Sharp Point (Pixel Tajam)",
            "Dither Diffusion (Floyd-Steinberg)",
            "Smooth (Area-Average)"
        ), defaultIdx = 1) { reprocess() }
        root.addView(spinnerSampling)

        root.addView(makeLabel("Mode Crop Gambar:"))
        spinnerCrop = makeSpinner(listOf("Center 1:1 (Persegi Tengah)", "Stretch to Fit (Tarik Penuh)")) { reprocess() }
        root.addView(spinnerCrop)

        txtDitherVal = makeLabel("Kekuatan Dither: 75%")
        root.addView(txtDitherVal)
        seekDither = SeekBar(this).apply {
            max = 100
            progress = 75
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    txtDitherVal.text = "Kekuatan Dither: $p%"
                    if (fromUser) reprocess()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        root.addView(seekDither)

        txtSpeedVal = makeLabel("Jeda Ketukan per Piksel: 0.080 detik")
        root.addView(txtSpeedVal)
        seekSpeed = SeekBar(this).apply {
            max = 290
            progress = 70 // 10 + 70 = 80ms
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val ms = 10 + p
                    AppState.speedDelayMs = ms.toLong()
                    txtSpeedVal.text = String.format("Jeda Ketukan per Piksel: %.3f detik", ms / 1000f)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        root.addView(seekSpeed)

        // Permissions & Launch Overlay
        root.addView(makeButton("1️⃣ IZINKAN TAMPIL DI ATAS APLIKASI (OVERLAY)", "#C9822B") {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                Toast.makeText(this, "Izin Overlay sudah aktif!", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(makeButton("2️⃣ AKTIFKAN AUTO-TAP (ACCESSIBILITY)", "#C9822B") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        root.addView(makeButton("🚀 BUKA PANEL MELAYANG DI ATAS GAME", "#1E5825") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Aktifkan izin Overlay (Tombol 1) terlebih dahulu!", Toast.LENGTH_LONG).show()
                return@makeButton
            }
            if (AutoTapAccessibilityService.instance == null) {
                Toast.makeText(this, "Aktifkan Accessibility Service AutoPixel (Tombol 2) terlebih dahulu!", Toast.LENGTH_LONG).show()
                return@makeButton
            }
            val intent = Intent(this, FloatingOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
            Toast.makeText(this, "Panel melayang aktif! Sekarang buka game Durango.", Toast.LENGTH_LONG).show()
        })

        setContentView(scroll)
    }

    private fun makeLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#2B1A11"))
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setPadding(0, 18, 0, 6)
    }

    private fun makeButton(label: String, hexColor: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor(hexColor))
        setTypeface(null, Typeface.BOLD)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 14, 0, 0) }
        setOnClickListener { onClick() }
    }

    private fun makeSpinner(items: List<String>, defaultIdx: Int = 0, onSelect: () -> Unit): Spinner {
        return Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items)
            setSelection(defaultIdx)
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p0: android.widget.AdapterView<*>?, p1: android.view.View?, pos: Int, id: Long) {
                    onSelect()
                }
                override fun onNothingSelected(p0: android.widget.AdapterView<*>?) {}
            }
        }
    }

    private fun loadImageFromUri(uri: Uri) {
        contentResolver.openInputStream(uri)?.use { stream ->
            originalBitmap = BitmapFactory.decodeStream(stream)
            imgOriginal.setImageBitmap(originalBitmap)
            reprocess()
        }
    }

    private fun reprocess() {
        val src = originalBitmap ?: return
        val targetSize = if (spinnerSize.selectedItemPosition == 0) 32 else 16
        val level = spinnerLevel.selectedItemPosition + 1
        val sampling = spinnerSampling.selectedItemPosition
        val crop = spinnerCrop.selectedItemPosition
        val dither = seekDither.progress / 100f

        val res = DurangoEngine.quantizeBitmap(src, targetSize, level, sampling, dither, crop)
        AppState.quantizedResult = res
        AppState.colorLevel = level

        // Upscale with Nearest Neighbor (filter = false) so pixels stay crisp in preview
        val crispPreview = Bitmap.createScaledBitmap(res.previewBitmap, 340, 340, false)
        AppState.previewBitmap = crispPreview
        imgQuantized.setImageBitmap(crispPreview)

        val estSec = (res.size * res.size * AppState.speedDelayMs) / 1000
        txtStats.text = "Hasil: ${res.size}x${res.size} px • ${res.usedColors} warna Durango • Est. waktu: ~${estSec}d"
    }

    private fun copyBlueprint() {
        val res = AppState.quantizedResult
        if (res == null) {
            Toast.makeText(this, "Pilih gambar terlebih dahulu!", Toast.LENGTH_SHORT).show()
            return
        }
        val code = DurangoEngine.encodeRle(res.indices)
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Durango Blueprint", code))
        Toast.makeText(this, "Blueprint RLE (${code.length} karakter) disalin!", Toast.LENGTH_LONG).show()
    }

    private fun showImportDialog() {
        val input = EditText(this).apply {
            hint = "Tempel kode Blueprint RLE di sini (misal: A0*32...)"
            minLines = 3
        }
        AlertDialog.Builder(this)
            .setTitle("📥 Import Blueprint Code")
            .setView(input)
            .setPositiveButton("Terapkan") { _, _ ->
                val decoded = DurangoEngine.decodeRle(input.text.toString())
                if (decoded == null) {
                    Toast.makeText(this, "Format kode Blueprint tidak valid!", Toast.LENGTH_LONG).show()
                } else {
                    val (size, indices) = decoded
                    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                    val used = HashSet<Int>()
                    for (i in indices.indices) {
                        val cIdx = indices[i]
                        used.add(cIdx)
                        bmp.setPixel(i % size, i / size, DurangoEngine.FULL_PALETTE[cIdx])
                    }
                    val res = DurangoEngine.QuantizeResult(bmp, indices, size, used.size)
                    AppState.quantizedResult = res
                    val crisp = Bitmap.createScaledBitmap(bmp, 340, 340, false)
                    imgQuantized.setImageBitmap(crisp)
                    txtStats.text = "Blueprint dimuat: ${size}x${size} px • ${used.size} warna"
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
