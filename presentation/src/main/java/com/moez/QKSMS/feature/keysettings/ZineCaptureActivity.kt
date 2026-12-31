package com.moez.QKSMS.feature.keysettings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.preference.PreferenceManager
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.moez.QKSMS.R
import com.moez.QKSMS.common.theme.ThemePacks

/**
 * Key QR scanner in the Cyber-Zine Pop style. Scanning itself is still zxing's; this only swaps
 * the layout and handles a refused camera permission with a readable card instead of zxing's
 * "camera framework bug" dialog.
 */
class ZineCaptureActivity : CaptureActivity() {

    private lateinit var denied: View

    override fun initializeContent(): DecoratedBarcodeView {
        setContentView(R.layout.zine_capture)
        return findViewById(R.id.zxing_barcode_scanner)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val packId = prefs.getString("theme_pack", "") ?: ""
        val pack = ThemePacks.byId(packId)
        val accent = pack?.accent ?: prefs.getInt("theme", 0xFFC6F100.toInt())

        val scanner = findViewById<DecoratedBarcodeView>(R.id.zxing_barcode_scanner)
        scanner.setStatusText("")
        scanner.viewFinder?.visibility = View.INVISIBLE

        val overlay = findViewById<ZineScannerOverlay>(R.id.scanOverlay)
        overlay.bracketA = if (pack?.needsDarkInk(0xFFC6F100.toInt()) == true && accent != 0xFFC6F100.toInt()) accent else 0xFFC6F100.toInt()
        overlay.invalidate()

        val title = findViewById<TextView>(R.id.scanTitle)
        title.backgroundTintList = ColorStateList.valueOf(accent)
        title.setTextColor(if (contrast(accent, Color.BLACK) >= contrast(accent, Color.WHITE)) Color.BLACK else Color.WHITE)
        findViewById<TextView>(R.id.scanHint).backgroundTintList = ColorStateList.valueOf(0xFFF3EEE2.toInt())

        findViewById<View>(R.id.scanBack).setOnClickListener { finish() }

        denied = findViewById(R.id.scanDenied)
        findViewById<View>(R.id.scanAllow).setOnClickListener {
            denied.visibility = View.GONE
            androidx.core.app.ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), REQ)
        }
        findViewById<View>(R.id.scanAppSettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    override fun onResume() {
        super.onResume()
        // Came back from app settings: if the camera is allowed now, hide the card
        if (::denied.isInitialized && hasCamera()) denied.visibility = View.GONE
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (permissions.contains(Manifest.permission.CAMERA) && !hasCamera()) {
            // Don't call zxing here: it would show its own error dialog and close
            denied.visibility = View.VISIBLE
            return
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (::denied.isInitialized) denied.visibility = View.GONE
    }

    private fun hasCamera() =
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun contrast(a: Int, b: Int): Double {
        fun lum(c: Int): Double {
            fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
            return 0.2126 * ch(Color.red(c)) + 0.7152 * ch(Color.green(c)) + 0.0722 * ch(Color.blue(c))
        }
        val l1 = lum(a); val l2 = lum(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    companion object { private const val REQ = 250 }
}
