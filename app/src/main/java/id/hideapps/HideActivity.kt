package id.hideapps

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

/** Layar pengaturan (dibuka setelah PIN benar): pilih aplikasi yang mau disembunyikan. */
class HideActivity : Activity() {

    private lateinit var adapter: Adapter
    private lateinit var status: TextView
    private var apps: List<AppEntry> = emptyList()
    private val hidden = mutableSetOf<String>()
    private val locked = mutableSetOf<String>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101418"))
            setPadding(dp(12), dp(24), dp(12), dp(12))
        }

        root.addView(TextView(this).apply {
            text = "Sembunyikan & Kunci Aplikasi"
            textSize = 22f
            setTextColor(Color.WHITE)
        })

        status = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(4), 0, dp(8))
        }
        root.addView(status)

        fun row(vararg b: Pair<String, () -> Unit>) = LinearLayout(this).apply {
            b.forEach { (label, action) ->
                addView(Button(context).apply {
                    text = label
                    textSize = 12f
                    setOnClickListener { action() }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        }
        root.addView(row("Sembunyikan Semua" to { confirmHideAll() }, "Tampilkan Semua" to { setAll(false) }))
        root.addView(row("Kunci Semua" to { lockAll(true) }, "Buka Semua Kunci" to { lockAll(false) }))
        root.addView(row("Mode Kiosk ON/OFF" to { toggleKiosk() }, "Lepas Device Owner" to { releaseOwner() }))
        root.addView(row(
            "Ganti PIN" to { Hider.createPin(this) },
            "Aktifkan Kunci" to { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            "Jadikan Launcher" to { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        ))

        adapter = Adapter()
        root.addView(ListView(this).apply { adapter = this@HideActivity.adapter },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        apps = Hider.allApps(this)
        hidden.clear(); hidden.addAll(Hider.hiddenSet(this))
        locked.clear(); locked.addAll(Hider.lockedSet(this))
        val owner = Hider.isDeviceOwner(this)
        status.text = (if (owner)
            "Mode: DEVICE OWNER — aplikasi disembunyikan di level sistem (tidak muncul di launcher mana pun)."
        else
            "Mode: LAUNCHER — aplikasi hanya hilang dari launcher ini. Jadikan aplikasi ini launcher default.") +
            "\nKunci: " + (if (Hider.isLockServiceOn(this)) "AKTIF ✅"
                else "BELUM AKTIF ⚠️ — tekan 'Aktifkan Kunci', lalu nyalakan 'Kunci Aplikasi (Launcher Aman)'") +
            "\nMode Kiosk: " + (if (Hider.kioskOn(this)) "AKTIF 🔒" else "mati") +
            "\nTersembunyi: ${hidden.size} · Terkunci: ${locked.size} dari ${apps.size} aplikasi"
        adapter.notifyDataSetChanged()
    }

    private fun confirmHideAll() {
        AlertDialog.Builder(this)
            .setTitle("Sembunyikan semua aplikasi?")
            .setMessage("Untuk membukanya lagi: ketuk jam di layar utama 5x lalu masukkan PIN. Jangan lupa PIN Anda!")
            .setPositiveButton("Ya") { _, _ -> setAll(true) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun setAll(hide: Boolean) {
        // Di mode Device Owner, Pengaturan sistem tidak ikut disembunyikan agar HP tetap bisa diurus.
        val keep = if (Hider.isDeviceOwner(this)) Hider.settingsPackage(this) else null
        apps.filter { it.pkg != keep }.forEach { Hider.setHidden(this, it.pkg, hide) }
        reload()
    }

    private fun releaseOwner() {
        if (!Hider.isDeviceOwner(this)) {
            Toast.makeText(this, "Aplikasi ini bukan Device Owner", Toast.LENGTH_SHORT).show(); return
        }
        AlertDialog.Builder(this)
            .setTitle("Lepas Device Owner?")
            .setMessage("Semua aplikasi akan ditampilkan lagi dan Mode Kiosk dimatikan. Setelah itu aplikasi ini bisa di-uninstall biasa.")
            .setPositiveButton("Lepas") { _, _ ->
                setAll(false)
                Hider.setKiosk(this, false)
                val dpm = getSystemService(android.app.admin.DevicePolicyManager::class.java)
                @Suppress("DEPRECATION") dpm.clearDeviceOwnerApp(packageName)
                Toast.makeText(this, "Device Owner dilepas", Toast.LENGTH_SHORT).show()
                finish()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun toggleKiosk() {
        if (Hider.kioskOn(this)) {
            Hider.setKiosk(this, false)
            Toast.makeText(this, "Mode Kiosk dimatikan", Toast.LENGTH_SHORT).show()
            finish() // kembali ke Home, di sana kunci layar dilepas
            return
        }
        val msg = if (Hider.isDeviceOwner(this))
            "Status bar, notifikasi, tombol/gesture Home dan Recent akan dimatikan. " +
            "Hanya launcher ini dan aplikasi yang tidak disembunyikan yang bisa dibuka."
        else
            "Layar akan disematkan (App pinning) ke launcher ini: aplikasi lain tidak bisa dibuka " +
            "dan gesture Home/Recent/notifikasi diblokir. Android akan meminta konfirmasi.\n\n" +
            "Catatan: tanpa Mode Device Owner, sematan masih bisa dilepas dengan menahan " +
            "tombol Back + Recent (atau swipe ke atas lalu tahan), jadi aktifkan " +
            "'Minta PIN sebelum melepas sematan' di Pengaturan > Keamanan."
        AlertDialog.Builder(this)
            .setTitle("Aktifkan Mode Kiosk?")
            .setMessage(msg + "\n\nUntuk keluar: ketuk jam 5x → PIN → Mode Kiosk ON/OFF.")
            .setPositiveButton("Aktifkan") { _, _ ->
                Hider.setKiosk(this, true)
                finish() // MainActivity akan memulai kiosk
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun lockAll(lock: Boolean) {
        apps.forEach { Hider.setLocked(this, it.pkg, lock) }
        reload()
    }

    inner class Adapter : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(p: Int) = apps[p]
        override fun getItemId(p: Int) = p.toLong()

        override fun getView(p: Int, convertView: View?, parent: ViewGroup?): View {
            val rowView = (convertView as? LinearLayout) ?: LinearLayout(this@HideActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(8), dp(4), dp(8))
                addView(ImageView(context), LinearLayout.LayoutParams(dp(40), dp(40)))
                addView(TextView(context).apply {
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    setPadding(dp(12), 0, 0, 0)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(Switch(context).apply { text = "Kunci "; setTextColor(Color.LTGRAY); textSize = 11f })
                addView(Switch(context).apply { text = "Sembunyi "; setTextColor(Color.LTGRAY); textSize = 11f })
            }
            val app = apps[p]
            (rowView.getChildAt(0) as ImageView).setImageDrawable(app.icon)
            (rowView.getChildAt(1) as TextView).text = app.label
            val lockSw = rowView.getChildAt(2) as Switch
            lockSw.setOnCheckedChangeListener(null)
            lockSw.isChecked = app.pkg in locked
            lockSw.setOnCheckedChangeListener { _, checked ->
                Hider.setLocked(this@HideActivity, app.pkg, checked)
                reload()
            }
            val hideSw = rowView.getChildAt(3) as Switch
            hideSw.setOnCheckedChangeListener(null)
            hideSw.isChecked = app.pkg in hidden
            hideSw.setOnCheckedChangeListener { _, checked ->
                Hider.setHidden(this@HideActivity, app.pkg, checked)
                reload()
            }
            return rowView
        }
    }
}
