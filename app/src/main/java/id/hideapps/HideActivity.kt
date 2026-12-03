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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101418"))
            setPadding(dp(12), dp(24), dp(12), dp(12))
        }

        root.addView(TextView(this).apply {
            text = "Sembunyikan Aplikasi"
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
        root.addView(row(
            "Ganti PIN" to { Hider.createPin(this) },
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
        val owner = Hider.isDeviceOwner(this)
        status.text = (if (owner)
            "Mode: DEVICE OWNER — aplikasi disembunyikan di level sistem (tidak muncul di launcher mana pun)."
        else
            "Mode: LAUNCHER — aplikasi hanya hilang dari launcher ini. Jadikan aplikasi ini launcher default.") +
            "\nTersembunyi: ${hidden.size} dari ${apps.size} aplikasi"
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
                addView(Switch(context))
            }
            val app = apps[p]
            (rowView.getChildAt(0) as ImageView).setImageDrawable(app.icon)
            (rowView.getChildAt(1) as TextView).text = app.label
            val sw = rowView.getChildAt(2) as Switch
            sw.setOnCheckedChangeListener(null)
            sw.isChecked = app.pkg in hidden
            sw.setOnCheckedChangeListener { _, checked ->
                Hider.setHidden(this@HideActivity, app.pkg, checked)
                reload()
            }
            return rowView
        }
    }
}
