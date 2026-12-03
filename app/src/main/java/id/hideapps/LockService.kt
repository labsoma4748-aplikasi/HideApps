package id.hideapps

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent

/**
 * Memantau aplikasi yang sedang dibuka. Jika aplikasi itu dikunci,
 * tampilkan LockActivity (layar PIN) di atasnya.
 */
class LockService : AccessibilityService() {

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            Hider.unlockedPkg = null // layar mati = kunci lagi semuanya
        }
    }

    override fun onServiceConnected() {
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onDestroy() {
        try { unregisterReceiver(screenOff) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        val cls = e.className?.toString() ?: return
        if (pkg == packageName) return

        // Hanya tanggapi Activity sungguhan (abaikan keyboard, popup, status bar, dll.)
        val isActivity = try {
            packageManager.getActivityInfo(ComponentName(pkg, cls), 0); true
        } catch (_: Exception) { false }
        if (!isActivity) return

        if (pkg != Hider.unlockedPkg) Hider.unlockedPkg = null // pindah aplikasi → kunci lagi

        if (Hider.isLocked(this, pkg) && Hider.unlockedPkg != pkg) {
            startActivity(
                Intent(this, LockActivity::class.java)
                    .putExtra(LockActivity.EXTRA_PKG, pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
    }

    override fun onInterrupt() {}
}
