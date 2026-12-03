package com.wibtech.fiat500l

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var obdManager: ObdManager
    private lateinit var mapView: MapView
    private var carMarker: Marker? = null
    private var nightDimmed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_main)

        requestRuntimePermissions()
        setupDarkMap()
        setupTelemetryAndCarCard()
        setupMediaCard()
        setupBottomDock()
    }

    private fun requestRuntimePermissions() {
        val perms = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (perms.any { ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
            ActivityCompat.requestPermissions(this, perms, 101)
        }
    }

    private fun createNavArrowDrawable(): BitmapDrawable {
        val size = 72
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.parseColor("#332E8BFF")
        c.drawCircle(size / 2f, size / 2f, 32f, p)
        p.color = Color.parseColor("#2E8BFF")
        val path = Path().apply {
            moveTo(size / 2f, 12f)
            lineTo(size - 16f, size - 16f)
            lineTo(size / 2f, size - 26f)
            lineTo(16f, size - 16f)
            close()
        }
        c.drawPath(path, p)
        return BitmapDrawable(resources, bmp)
    }

    private fun setupDarkMap() {
        mapView = findViewById(R.id.mapView)
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(15.5)

        val defaultPoint = GeoPoint(51.786, -1.586)
        mapView.controller.setCenter(defaultPoint)

        carMarker = Marker(mapView).apply {
            position = defaultPoint
            icon = createNavArrowDrawable()
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            title = "Fiat 500L"
        }
        mapView.overlays.add(carMarker)

        findViewById<View>(R.id.btnRecenterMap).setOnClickListener {
            carMarker?.position?.let { mapView.controller.animateTo(it) }
        }
        findViewById<View>(R.id.btnOpenWazeFull).setOnClickListener {
            launchFirstAvailable(listOf("com.waze", "com.google.android.apps.maps"))
        }

        startGpsTracking()
    }

    private fun startGpsTracking() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val listener = LocationListener { loc: Location ->
            val pt = GeoPoint(loc.latitude, loc.longitude)
            carMarker?.position = pt
            if (loc.hasBearing()) carMarker?.rotation = -loc.bearing
            mapView.controller.animateTo(pt)
            mapView.invalidate()
        }
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1500L, 3f, listener)
        } catch (_: Exception) { }
    }

    private fun setupTelemetryAndCarCard() {
        val tvObdStatus = findViewById<TextView>(R.id.tvObdStatus)
        val tvSpeedBig = findViewById<TextView>(R.id.tvSpeedBig)
        val fiatCarView = findViewById<FiatCarCanvasView>(R.id.fiatCarView)
        val tvCoolant = findViewById<TextView>(R.id.tvCoolantCompact)
        val tvBattery = findViewById<TextView>(R.id.tvBatteryCompact)
        val tvDpfSoot = findViewById<TextView>(R.id.tvDpfSootCompact)
        val tvDpfStatus = findViewById<TextView>(R.id.tvDpfStatusCompact)
        val nightOverlay = findViewById<View>(R.id.nightDimOverlay)

        findViewById<View>(R.id.btnNightMode).setOnClickListener {
            nightDimmed = !nightDimmed
            nightOverlay.visibility = if (nightDimmed) View.VISIBLE else View.GONE
            fiatCarView.headlightsOn = nightDimmed
        }

        findViewById<View>(R.id.btnCarSettings).setOnClickListener {
            val carApp = listOf("com.ts.canbus", "com.xyauto.carinfo", "com.forfan.carsetting")
                .firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
            if (carApp != null) startActivity(carApp)
            else startActivity(Intent(Settings.ACTION_SETTINGS))
        }

        obdManager = ObdManager { data ->
            tvObdStatus.text = data.connectionLabel
            tvSpeedBig.text = data.speedMph.toString()
            tvCoolant.text = "Coolant: ${data.coolantTempC}C"
            tvBattery.text = String.format(Locale.UK, "Battery: %.1fV", data.batteryVolts)
            tvDpfSoot.text = "DPF Soot: ${data.dpfSootPercent}%"
            fiatCarView.dpfRegenActive = data.dpfRegenActive

            if (data.dpfRegenActive) {
                tvDpfStatus.text = "DPF: REGEN ACTIVE"
                tvDpfStatus.setTextColor(Color.parseColor("#F39C12"))
            } else {
                tvDpfStatus.text = "DPF: NORMAL"
                tvDpfStatus.setTextColor(Color.parseColor("#2ECC71"))
            }
        }

        tvObdStatus.setOnClickListener { showObdSourceDialog() }
        obdManager.startDemoMode(lifecycleScope)
    }

    private fun setupMediaCard() {
        val ivArt = findViewById<ImageView>(R.id.ivAlbumArt)
        val tvSource = findViewById<TextView>(R.id.tvMediaSource)
        val tvTitle = findViewById<TextView>(R.id.tvTrackTitle)
        val tvArtist = findViewById<TextView>(R.id.tvTrackArtist)
        val btnPlayPause = findViewById<ImageButton>(R.id.btnMediaPlayPause)

        findViewById<View>(R.id.btnMediaPrev).setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        btnPlayPause.setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        findViewById<View>(R.id.btnMediaNext).setOnClickListener { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }

        tvTitle.setOnClickListener {
            val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
            if (!enabled.contains(packageName)) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        lifecycleScope.launch {
            while (isActive) {
                val info = MediaNotificationListener.getActiveMedia(this@MainActivity)
                if (info != null) {
                    tvSource.text = "NOW PLAYING - ${info.sourceApp}"
                    tvTitle.text = info.title
                    tvArtist.text = info.artist
                    if (info.albumArt != null) ivArt.setImageBitmap(info.albumArt)
                    btnPlayPause.setImageResource(
                        if (info.isPlaying) android.R.drawable.ic_media_pause
                        else android.R.drawable.ic_media_play
                    )
                }
                delay(1500)
            }
        }
    }

    private fun setupBottomDock() {
        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager

        findViewById<View>(R.id.btnVolDown).setOnClickListener {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
        }
        findViewById<View>(R.id.btnVolUp).setOnClickListener {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
        }

        findViewById<View>(R.id.btnBrightDown).setOnClickListener { adjustWindowBrightness(-0.15f) }
        findViewById<View>(R.id.btnBrightUp).setOnClickListener { adjustWindowBrightness(+0.15f) }

        bindDockIcon(findViewById(R.id.dockZlink), listOf("com.zjinnova.zlink", "com.zjinnova.zlink5", "com.carletter.car"))
        bindDockIcon(findViewById(R.id.dockWaze), listOf("com.waze", "com.google.android.apps.maps"))
        bindDockIcon(findViewById(R.id.dockSpotify), listOf("com.spotify.music", "com.spotify.lite"))
        bindDockIcon(findViewById(R.id.dockRadio), listOf("com.ts.MainUI", "com.xyauto.radio", "com.android.fmradio", "com.qf.radio"))

        findViewById<View>(R.id.dockAppDrawer).setOnClickListener { showInstalledAppsDialog() }
        findViewById<View>(R.id.dockObdCodes).setOnClickListener { showDtcScannerDialog() }
    }

    private fun adjustWindowBrightness(delta: Float) {
        val lp = window.attributes
        val current = if (lp.screenBrightness < 0f) 0.7f else lp.screenBrightness
        lp.screenBrightness = (current + delta).coerceIn(0.1f, 1.0f)
        window.attributes = lp
    }

    private fun bindDockIcon(iconView: ImageView, packages: List<String>) {
        val pkg = packages.firstOrNull { packageManager.getLaunchIntentForPackage(it) != null }
        if (pkg != null) {
            try { iconView.setImageDrawable(packageManager.getApplicationIcon(pkg)) } catch (_: Exception) { }
        }
        iconView.setOnClickListener { launchFirstAvailable(packages) }
    }

    private fun launchFirstAvailable(packages: List<String>) {
        val intent = packages.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (intent != null) startActivity(intent)
        else Toast.makeText(this, "App not installed yet", Toast.LENGTH_SHORT).show()
    }

    private fun sendMediaKey(keyCode: Int) {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun showInstalledAppsDialog() {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        val names = apps.map { it.loadLabel(pm).toString() }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("All Head Unit Apps")
            .setItems(names) { _, idx ->
                val pkg = apps[idx].activityInfo.packageName
                pm.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
            }
            .show()
    }

    private fun showDtcScannerDialog() {
        lifecycleScope.launch {
            val codes = obdManager.readStoredDtcs()
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Fiat 500L ECU Fault Codes (OBD-II)")
                .setItems(codes.toTypedArray(), null)
                .setPositiveButton("Clear Fault Codes") { _, _ ->
                    lifecycleScope.launch {
                        val ok = obdManager.clearStoredDtcs()
                        val msg = if (ok) "ECU fault codes cleared" else "Connect live OBD-II adapter first"
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    private fun showObdSourceDialog() {
        val options = arrayOf(
            "Connect Bluetooth OBD-II Adapter",
            "Connect Wi-Fi OBD-II (192.168.0.10:35000)",
            "Demo Mode (Simulated Telemetry)"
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

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        obdManager.stop()
    }
}
