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

    private fun dp(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }

        // Header: logo + judul
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(12))
            addView(ImageView(context).apply { setImageResource(R.drawable.logo) },
                LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                addView(Ui.title(context, "Pengaturan", 22f))
                addView(TextView(context).apply {
                    text = "Sembunyikan & kunci aplikasi"
                    textSize = 13f
                    setTextColor(Ui.TEXT_DIM)
                })
            })
        })

        // Kartu status
        status = TextView(this).apply {
            textSize = 12.5f
            setTextColor(Color.WHITE)
            setLineSpacing(dp(3).toFloat(), 1f)
            background = Ui.glass(context, 18, 0x22)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        root.addView(status)

        fun row(vararg b: Triple<String, Boolean, () -> Unit>) = LinearLayout(this).apply {
            setPadding(0, dp(8), 0, 0)
            b.forEachIndexed { i, (label, primary, action) ->
                addView(Ui.button(context, label, primary, action),
                    LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                        if (i > 0) leftMargin = dp(8)
                    })
            }
        }
        root.addView(row(Triple("🙈 Sembunyikan Semua", true) { confirmHideAll() },
            Triple("👁 Tampilkan Semua", false) { setAll(false) }))
        root.addView(row(Triple("🔒 Kunci Semua", true) { lockAll(true) },
            Triple("🔓 Buka Semua Kunci", false) { lockAll(false) }))
        root.addView(row(Triple("📌 Mode Kiosk", false) { toggleKiosk() },
            Triple("🔑 Ganti PIN", false) { Hider.createPin(this) }))
        root.addView(row(
            Triple("♿ Aktifkan Kunci", false) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            Triple("🏠 Jadikan Launcher", false) { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) },
            Triple("⏏ Lepas Owner", false) { releaseOwner() }
        ))
        root.addView(row(Triple("📅 Koreksi Tanggal Hijriah", false) { koreksiHijriah() }))

        // Daftar aplikasi dalam kartu kaca
        adapter = Adapter()
        val list = ListView(this).apply {
            adapter = this@HideActivity.adapter
            divider = null
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            background = Ui.glass(context, 20, 0x1A)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            clipToPadding = false
        }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(12); bottomMargin = dp(8) })

        setContentView(Ui.withWallpaper(this, root, dim = 170))
        Ui.edgeToEdge(this, root, dp(8), dp(4))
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
        status.text = "🙈 ${hidden.size} tersembunyi   ·   🔒 ${locked.size} terkunci   ·   ${apps.size} aplikasi" +
            "\n" + (if (owner) "🛡 Mode Device Owner: sembunyi total di seluruh sistem"
                     else "📱 Mode Launcher: aplikasi hilang dari layar utama ini") +
            "\n" + (if (Hider.isLockServiceOn(this)) "✅ Layanan kunci aktif"
                     else "⚠️ Layanan kunci belum aktif — tekan ‘Aktifkan Kunci’") +
            "\n" + (if (Hider.kioskOn(this)) "📌 Mode Kiosk: AKTIF" else "📌 Mode Kiosk: mati")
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

    private fun koreksiHijriah() {
        val pilihan = arrayOf("−2 hari", "−1 hari", "0 (tanpa koreksi)", "+1 hari", "+2 hari")
        val now = Waktu.koreksi(this)
        AlertDialog.Builder(this)
            .setTitle("Koreksi Tanggal Hijriah")
            .setSingleChoiceItems(pilihan, now + 2) { d, i ->
                Waktu.setKoreksi(this, i - 2)
                Toast.makeText(this, Waktu.hijriah(this), Toast.LENGTH_LONG).show()
                d.dismiss()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun lockAll(lock: Boolean) {
        apps.forEach { Hider.setLocked(this, it.pkg, lock) }
        reload()
    }

    /** Chip toggle bulat: biru saat aktif, kaca saat mati. */
    private fun chip(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(7), dp(12), dp(7))
    }

    private fun styleChip(c: TextView, on: Boolean) {
        c.background = if (on) Ui.solid(this, Ui.ACCENT, 16) else Ui.glass(this, 16, 0x1A)
        c.alpha = if (on) 1f else 0.8f
    }

    inner class Adapter : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(p: Int) = apps[p]
        override fun getItemId(p: Int) = p.toLong()

        override fun getView(p: Int, convertView: View?, parent: ViewGroup?): View {
            val rowView = (convertView as? LinearLayout) ?: LinearLayout(this@HideActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(8), dp(8))
                addView(ImageView(context), LinearLayout.LayoutParams(dp(42), dp(42)))
                addView(TextView(context).apply {
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(dp(12), 0, dp(8), 0)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(chip("🔒 Kunci"))
                addView(chip("🙈 Sembunyi"), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(6) })
            }
            val app = apps[p]
            (rowView.getChildAt(0) as ImageView).setImageDrawable(app.icon)
            (rowView.getChildAt(1) as TextView).text = app.label

            val lockChip = rowView.getChildAt(2) as TextView
            styleChip(lockChip, app.pkg in locked)
            lockChip.setOnClickListener {
                Hider.setLocked(this@HideActivity, app.pkg, app.pkg !in locked)
                reload()
            }
            val hideChip = rowView.getChildAt(3) as TextView
            styleChip(hideChip, app.pkg in hidden)
            hideChip.setOnClickListener {
                Hider.setHidden(this@HideActivity, app.pkg, app.pkg !in hidden)
                reload()
            }
            // baris tersembunyi tampil lebih redup
            rowView.getChildAt(0).alpha = if (app.pkg in hidden) 0.4f else 1f
            return rowView
        }
    }
}
