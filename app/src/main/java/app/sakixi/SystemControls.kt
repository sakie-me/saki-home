package app.sakixi

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.app.NotificationManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import kotlin.math.roundToInt

/** List the panel tiles; never change a key, it is stored on the phone. */
enum class PanelTile(val label: Int, val key: String) {
    WIFI(R.string.tuile_wifi, "WIFI"), MOBILE_DATA(R.string.tuile_donnees, "DONNEES"), BLUETOOTH(R.string.tuile_bluetooth, "BLUETOOTH"),
    AIRPLANE(R.string.tuile_avion, "AVION"), TORCH(R.string.tuile_torche, "TORCHE"), DND(R.string.tuile_npd, "NPD"),
    ROTATION(R.string.tuile_rotation, "ROTATION"), LOCATION(R.string.tuile_position, "POSITION"),
    SHAZAM(R.string.tuile_shazam, "SHAZAM"),
    BATTERY_SAVER(R.string.tuile_eco, "ECO"),
    CALCULATOR(R.string.tuile_calculatrice, "CALCULATRICE"),
    TIMER(R.string.tuile_minuteur, "MINUTEUR");

    /** True for a tile without an ON / OFF state. */
    val isTool get() = this == SHAZAM || this == CALCULATOR || this == TIMER
}

/** Store the chosen tiles, in order. */
object PanelTiles {
    val DEFAULT = listOf(PanelTile.WIFI, PanelTile.MOBILE_DATA, PanelTile.BLUETOOTH, PanelTile.AIRPLANE, PanelTile.TORCH,
        PanelTile.DND, PanelTile.ROTATION, PanelTile.LOCATION, PanelTile.SHAZAM)
    const val MAX = 12
    fun read(ctx: Context): MutableList<PanelTile> {
        val raw = ctx.getSharedPreferences("sakixi", Context.MODE_PRIVATE).getString("tuiles", null) ?: return DEFAULT.toMutableList()
        return raw.split(',').mapNotNull { k -> PanelTile.entries.firstOrNull { it.key == k } }.distinct().toMutableList()
    }
    fun save(ctx: Context, l: List<PanelTile>) {
        ctx.getSharedPreferences("sakixi", Context.MODE_PRIVATE).edit().putString("tuiles", l.joinToString(",") { it.key }).commit()
    }
}

/** Read the settings with regular APIs, change them with shell commands through Shizuku. */
class SystemControls(private val ctx: Context, private val shell: ShellAccess) {

    private val wm = ctx.getSystemService(WifiManager::class.java)
    private val tm = ctx.getSystemService(TelephonyManager::class.java)
    private val bt = ctx.getSystemService(BluetoothManager::class.java)?.adapter
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val lm = ctx.getSystemService(LocationManager::class.java)
    private val pm = ctx.getSystemService(PowerManager::class.java)
    private val am = ctx.getSystemService(AudioManager::class.java)
    private val cam = ctx.getSystemService(CameraManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    private val flashId: String? = runCatching {
        cam.cameraIdList.firstOrNull { cam.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    }.getOrNull()
    private var torchOn = false
    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) { if (id == flashId) torchOn = enabled }
    }
    init { runCatching { cam.registerTorchCallback(torchCallback, main) } }

    fun close() { runCatching { cam.unregisterTorchCallback(torchCallback) } }

    /** Requested states, shown for 2.5 s until the system catches up. */
    private val wanted = mutableMapOf<PanelTile, Pair<Boolean, Long>>()

    fun read(t: PanelTile): Boolean {
        wanted[t]?.let { (v, at) -> if (System.currentTimeMillis() - at < 2500) return v else wanted.remove(t) }
        val cr = ctx.contentResolver
        return runCatching {
            when (t) {
                PanelTile.WIFI -> wm.isWifiEnabled
                PanelTile.MOBILE_DATA -> tm.isDataEnabled
                PanelTile.BLUETOOTH -> bt?.isEnabled == true
                PanelTile.AIRPLANE -> Settings.Global.getInt(cr, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
                PanelTile.TORCH -> torchOn
                PanelTile.DND -> nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                PanelTile.ROTATION -> Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                PanelTile.LOCATION -> lm.isLocationEnabled
                PanelTile.SHAZAM, PanelTile.CALCULATOR, PanelTile.TIMER -> false
                PanelTile.BATTERY_SAVER -> pm.isPowerSaveMode
            }
        }.getOrDefault(false)
    }

    /** Toggle a tile; return false if Shizuku is needed but missing. */
    fun toggle(t: PanelTile): Boolean {
        val on = !read(t)
        if (t == PanelTile.TORCH) {
            flashId?.let { runCatching { cam.setTorchMode(it, on) } }
            wanted[t] = on to System.currentTimeMillis()
            return true
        }
        if (!shell.granted) return false
        val cmd = when (t) {
            PanelTile.WIFI -> "svc wifi " + if (on) "enable" else "disable"
            PanelTile.MOBILE_DATA -> "svc data " + if (on) "enable" else "disable"
            PanelTile.BLUETOOTH -> "cmd bluetooth_manager " + if (on) "enable" else "disable"
            PanelTile.AIRPLANE -> "cmd connectivity airplane-mode " + if (on) "enable" else "disable"
            PanelTile.DND -> "cmd notification set_dnd " + if (on) "on" else "off"
            PanelTile.ROTATION -> "settings put system accelerometer_rotation " + if (on) "1" else "0"
            PanelTile.LOCATION -> "cmd location set-location-enabled $on"
            PanelTile.BATTERY_SAVER -> "cmd power set-mode " + if (on) "1" else "0"
            PanelTile.TORCH -> return true
            PanelTile.SHAZAM, PanelTile.CALCULATOR, PanelTile.TIMER -> return true
        }
        wanted[t] = on to System.currentTimeMillis()
        shell.execute(cmd)
        return true
    }

    /** Return the settings page of a tile; `fallback` = opened because Shizuku is missing. */
    fun settingsIntent(t: PanelTile, fallback: Boolean): Intent = Intent(
        when (t) {
            PanelTile.WIFI -> if (fallback) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            PanelTile.MOBILE_DATA, PanelTile.AIRPLANE ->
                if (fallback) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
            PanelTile.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            PanelTile.TORCH -> Settings.ACTION_DISPLAY_SETTINGS
            PanelTile.DND -> "android.settings.ZEN_MODE_SETTINGS"
            PanelTile.ROTATION -> Settings.ACTION_DISPLAY_SETTINGS
            PanelTile.LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            PanelTile.SHAZAM, PanelTile.CALCULATOR, PanelTile.TIMER -> Settings.ACTION_SETTINGS
            PanelTile.BATTERY_SAVER -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        }
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    // Read through "cmd display": adaptive brightness overwrites the system setting.
    private var knownBrightness = 0.5f
    fun brightness(): Float = knownBrightness

    fun refreshBrightness(done: () -> Unit = {}) {
        val requestedAt = System.currentTimeMillis()
        shell.execute("cmd display get-brightness --unit percentage") { r ->
            // Drop an answer older than the last slider move, or the slider jumps back.
            if (lastTouch < requestedAt) r?.trim()?.toFloatOrNull()?.let { knownBrightness = (it / 100f).coerceIn(0f, 1f) }
            done()
        }
    }

    private var lastCommand = 0L
    private var lastTouch = 0L
    fun setBrightness(f: Float, isFinal: Boolean) {
        knownBrightness = f.coerceIn(0f, 1f); lastTouch = System.currentTimeMillis()
        shell.setBrightness(knownBrightness, isFinal) {
            val now = System.currentTimeMillis()
            if (isFinal || now - lastCommand >= 60) {
                lastCommand = now
                val pct = "%.1f".format(java.util.Locale.ROOT, knownBrightness * 100f)
                shell.execute("cmd display set-brightness $pct --unit percentage")
            }
        }
    }

    fun volume(): Float {
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return am.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
    }
    fun setVolume(f: Float) {
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (f.coerceIn(0f, 1f) * max).roundToInt(), 0)
    }
}
