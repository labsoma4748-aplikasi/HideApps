package id.hideapps

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import java.security.MessageDigest

class AdminReceiver : DeviceAdminReceiver()

data class AppEntry(val pkg: String, val label: String, val icon: Drawable)

/**
 * Logika inti: menyimpan daftar aplikasi tersembunyi + PIN,
 * dan (jika aplikasi ini Device Owner) menyembunyikan aplikasi di level sistem.
 */
object Hider {
    private const val PREFS = "hider"
    private const val KEY_HIDDEN = "hidden"
    private const val KEY_PIN = "pin"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- Daftar tersembunyi ----------
    fun hiddenSet(ctx: Context): Set<String> =
        prefs(ctx).getStringSet(KEY_HIDDEN, emptySet())!!.toSet()

    fun isDeviceOwner(ctx: Context): Boolean {
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
        return dpm.isDeviceOwnerApp(ctx.packageName)
    }

    fun setHidden(ctx: Context, pkg: String, hide: Boolean) {
        if (pkg == ctx.packageName) return // jangan pernah sembunyikan diri sendiri
        val set = hiddenSet(ctx).toMutableSet()
        if (hide) set.add(pkg) else set.remove(pkg)
        prefs(ctx).edit().putStringSet(KEY_HIDDEN, set).apply()

        if (isDeviceOwner(ctx)) {
            val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(ctx, AdminReceiver::class.java)
            try {
                dpm.setApplicationHidden(admin, pkg, hide)
            } catch (e: Exception) {
                Toast.makeText(ctx, "Gagal: $pkg", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Paket Pengaturan sistem — tidak ikut "Sembunyikan Semua" di Mode Device Owner agar HP tetap bisa diurus. */
    fun settingsPackage(ctx: Context): String? =
        ctx.packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName

    // ---------- Daftar aplikasi ----------
    fun launchableApps(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != ctx.packageName }
            .mapNotNull { entryFor(ctx, it) }
            .sortedBy { it.label.lowercase() }
    }

    /** Semua aplikasi termasuk yang sudah disembunyikan di level sistem. */
    fun allApps(ctx: Context): List<AppEntry> {
        val visible = launchableApps(ctx)
        val known = visible.map { it.pkg }.toSet()
        val extra = hiddenSet(ctx).filter { it !in known }.mapNotNull { entryFor(ctx, it) }
        return (visible + extra).sortedBy { it.label.lowercase() }
    }

    @Suppress("DEPRECATION")
    private fun entryFor(ctx: Context, pkg: String): AppEntry? = try {
        val pm = ctx.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 24) PackageManager.MATCH_UNINSTALLED_PACKAGES else 0
        val info = pm.getApplicationInfo(pkg, flags)
        AppEntry(pkg, pm.getApplicationLabel(info).toString(), pm.getApplicationIcon(info))
    } catch (e: Exception) {
        null // aplikasi sudah di-uninstall
    }

    // ---------- Kunci aplikasi ----------
    private const val KEY_LOCKED = "locked"

    /** Paket yang sedang dibuka kuncinya (berlaku sampai pindah ke aplikasi lain / layar mati). */
    @Volatile var unlockedPkg: String? = null

    fun lockedSet(ctx: Context): Set<String> =
        prefs(ctx).getStringSet(KEY_LOCKED, emptySet())!!.toSet()

    fun isLocked(ctx: Context, pkg: String) = pkg in lockedSet(ctx)

    fun setLocked(ctx: Context, pkg: String, lock: Boolean) {
        if (pkg == ctx.packageName) return
        val set = lockedSet(ctx).toMutableSet()
        if (lock) set.add(pkg) else set.remove(pkg)
        prefs(ctx).edit().putStringSet(KEY_LOCKED, set).apply()
    }

    fun isLockServiceOn(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val me = ComponentName(ctx, LockService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    // ---------- Posisi ikon di layar utama ----------
    private const val KEY_POS = "positions"

    fun positions(ctx: Context): MutableMap<String, Int> {
        val raw = prefs(ctx).getString(KEY_POS, "") ?: ""
        return raw.split(';').mapNotNull {
            val p = it.split('=')
            if (p.size == 2) p[1].toIntOrNull()?.let { i -> p[0] to i } else null
        }.toMap().toMutableMap()
    }

    fun savePositions(ctx: Context, map: Map<String, Int>) =
        prefs(ctx).edit().putString(KEY_POS, map.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()

    // ---------- Mode Kiosk ----------
    private const val KEY_KIOSK = "kiosk"

    fun kioskOn(ctx: Context) = prefs(ctx).getBoolean(KEY_KIOSK, false)

    fun setKiosk(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_KIOSK, on).apply()
        if (!on && isDeviceOwner(ctx)) {
            val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(ctx, AdminReceiver::class.java)
            dpm.clearPackagePersistentPreferredActivities(admin, ctx.packageName)
        }
    }

    fun inLockTask(ctx: Context): Boolean {
        val am = ctx.getSystemService(android.app.ActivityManager::class.java)
        return am.lockTaskModeState != android.app.ActivityManager.LOCK_TASK_MODE_NONE
    }

    /**
     * Device Owner: kunci total (status bar, notifikasi, Home, Recent mati), aplikasi yang
     * tidak disembunyikan tetap boleh dibuka.
     * Tanpa Device Owner: memakai "Sematkan aplikasi" (screen pinning) bawaan Android.
     */
    fun startKiosk(act: Activity) {
        if (isDeviceOwner(act)) {
            val dpm = act.getSystemService(DevicePolicyManager::class.java)
            val admin = ComponentName(act, AdminReceiver::class.java)
            val hidden = hiddenSet(act)
            val allowed = listOf(act.packageName) +
                launchableApps(act).map { it.pkg }.filter { it !in hidden }
            dpm.setLockTaskPackages(admin, allowed.toTypedArray())
            if (Build.VERSION.SDK_INT >= 28) {
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
            }
            val home = android.content.IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME); addCategory(Intent.CATEGORY_DEFAULT)
            }
            dpm.addPersistentPreferredActivity(admin, home, ComponentName(act, MainActivity::class.java))
        }
        if (!inLockTask(act)) {
            try { act.startLockTask() } catch (_: Exception) {}
        }
    }

    /** Layar penuh: sembunyikan status bar & navigation bar. */
    @Suppress("DEPRECATION")
    fun immersive(act: Activity) {
        act.window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    // ---------- PIN ----------
    private fun hash(pin: String, ctx: Context): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest((ctx.packageName + ":" + pin).toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hasPin(ctx: Context) = prefs(ctx).contains(KEY_PIN)

    fun savePin(ctx: Context, pin: String) =
        prefs(ctx).edit().putString(KEY_PIN, hash(pin, ctx)).apply()

    fun checkPin(ctx: Context, pin: String) =
        prefs(ctx).getString(KEY_PIN, null) == hash(pin, ctx)

    private fun pinField(act: Activity) = EditText(act).apply {
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        hint = "PIN (min. 4 angka)"
    }

    /** Minta PIN; jika belum ada PIN, minta pengguna membuatnya dulu. */
    fun askPin(act: Activity, onOk: () -> Unit) {
        if (!hasPin(act)) {
            createPin(act, onOk); return
        }
        val field = pinField(act)
        AlertDialog.Builder(act)
            .setTitle("Masukkan PIN")
            .setView(field)
            .setPositiveButton("OK") { _, _ ->
                if (checkPin(act, field.text.toString())) onOk()
                else Toast.makeText(act, "PIN salah", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun createPin(act: Activity, onOk: () -> Unit = {}) {
        val field = pinField(act)
        AlertDialog.Builder(act)
            .setTitle("Buat PIN baru")
            .setMessage("PIN ini dipakai untuk membuka pengaturan aplikasi tersembunyi.")
            .setView(field)
            .setPositiveButton("Simpan") { _, _ ->
                val p = field.text.toString()
                if (p.length < 4) {
                    Toast.makeText(act, "PIN minimal 4 angka", Toast.LENGTH_SHORT).show()
                } else {
                    savePin(act, p)
                    Toast.makeText(act, "PIN disimpan", Toast.LENGTH_SHORT).show()
                    onOk()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
