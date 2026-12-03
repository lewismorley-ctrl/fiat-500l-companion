package com.wibtech.fiat500l

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var obdManager: ObdManager
    private lateinit var gaugeSpeed: RadialGaugeView
    private lateinit var gaugeCoolant: RadialGaugeView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tvObdStatus = findViewById<TextView>(R.id.tvObdStatus)
        val tvVoltage = findViewById<TextView>(R.id.tvVoltage)
        val tvVoltageState = findViewById<TextView>(R.id.tvVoltageState)
        val tvDpfPercent = findViewById<TextView>(R.id.tvDpfPercent)
        val progressDpf = findViewById<ProgressBar>(R.id.progressDpf)
        val tvDpfStatus = findViewById<TextView>(R.id.tvDpfStatus)

        gaugeSpeed = findViewById<RadialGaugeView>(R.id.gaugeSpeed).apply {
            label = "VEHICLE SPEED"
            unit = "MPH"
            minValue = 0f
            maxValue = 120f
        }

        gaugeCoolant = findViewById<RadialGaugeView>(R.id.gaugeCoolant).apply {
            label = "COOLANT TEMP"
            unit = "°C"
            minValue = 40f
            maxValue = 120f
        }

        bindAppTile(
            tile = findViewById(R.id.btnZlink),
            iconView = findViewById(R.id.ivZlink),
            packages = listOf("com.zjinnova.zlink", "com.zjinnova.zlink5", "com.carletter.car")
        )
        bindAppTile(
            tile = findViewById(R.id.btnSpotify),
            iconView = findViewById(R.id.ivSpotify),
            packages = listOf("com.spotify.music", "com.spotify.lite")
        )
        bindAppTile(
            tile = findViewById(R.id.btnWaze),
            iconView = findViewById(R.id.ivWaze),
            packages = listOf("com.waze", "com.google.android.apps.maps")
        )
        bindAppTile(
            tile = findViewById(R.id.btnRadio),
            iconView = findViewById(R.id.ivRadio),
            packages = listOf("com.ts.MainUI", "com.xyauto.radio", "com.android.fmradio", "com.qf.radio")
        )

        findViewById<View>(R.id.btnCarSettings).setOnClickListener {
            val carApp = listOf("com.ts.canbus", "com.xyauto.carinfo", "com.forfan.carsetting")
                .firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
            if (carApp != null) {
                startActivity(carApp)
            } else {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        findViewById<View>(R.id.dockHome).setOnClickListener {
            Toast.makeText(this, "Fiat 500L Dashboard", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.dockNav).setOnClickListener {
            launchFirstAvailable(listOf("com.waze", "com.google.android.apps.maps"))
        }
        findViewById<View>(R.id.dockMedia).setOnClickListener {
            dispatchMediaNext()
        }
        findViewById<View>(R.id.dockVoice).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                Toast.makeText(this, "Voice Assistant not installed", Toast.LENGTH_SHORT).show()
            }
        }

        obdManager = ObdManager { data ->
            tvObdStatus.text = data.connectionLabel
            gaugeSpeed.currentValue = data.speedMph.toFloat()
            gaugeCoolant.currentValue = data.coolantTempC.toFloat()

            tvVoltage.text = String.format(Locale.UK, "%.1f V", data.batteryVolts)
            if (data.batteryVolts >= 13.4f) {
                tvVoltageState.text = "CHARGING OK"
                tvVoltageState.setTextColor(Color.parseColor("#2ECC71"))
            } else {
                tvVoltageState.text = "LOW VOLTAGE"
                tvVoltageState.setTextColor(Color.parseColor("#D91E2A"))
            }

            tvDpfPercent.text = "${data.dpfSootPercent}%"
            progressDpf.progress = data.dpfSootPercent

            if (data.dpfRegenActive) {
                tvDpfStatus.text = "● ACTIVE REGEN — KEEP DRIVING"
                tvDpfStatus.setTextColor(Color.parseColor("#F39C12"))
            } else {
                tvDpfStatus.text = "● NORMAL"
                tvDpfStatus.setTextColor(Color.parseColor("#2ECC71"))
            }
        }

        tvObdStatus.setOnClickListener { showObdSourceDialog() }
        obdManager.startDemoMode(lifecycleScope)
    }

    private fun bindAppTile(tile: View, iconView: ImageView, packages: List<String>) {
        val matchedPkg = packages.firstOrNull { pkg ->
            packageManager.getLaunchIntentForPackage(pkg) != null
        }
        if (matchedPkg != null) {
            try {
                iconView.setImageDrawable(packageManager.getApplicationIcon(matchedPkg))
            } catch (_: Exception) { }
        }
        tile.setOnClickListener { launchFirstAvailable(packages) }
    }

    private fun launchFirstAvailable(packages: List<String>) {
        val intent = packages.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (intent != null) {
            startActivity(intent)
        } else {
            Toast.makeText(this, "App not installed on head unit yet", Toast.LENGTH_SHORT).show()
        }
    }

    private fun dispatchMediaNext() {
        val audioManager = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_NEXT))
    }

    private fun showObdSourceDialog() {
        val options = arrayOf(
            "Connect Bluetooth OBD-II Adapter",
            "Connect Wi-Fi OBD-II (192.168.0.10:35000)",
            "Demo Mode (Simulated Gauges)"
        )
        AlertDialog.Builder(this)
            .setTitle("OBD-II Connection Source")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> obdManager.connectBluetoothObd(lifecycleScope)
                    1 -> obdManager.connectWifiObd(lifecycleScope)
                    2 -> obdManager.startDemoMode(lifecycleScope)
                }
            }
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        obdManager.stop()
    }
}
