package id.hideapps

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * Launcher (layar Home). Hanya menampilkan aplikasi yang TIDAK disembunyikan.
 * Cara rahasia membuka pengaturan: ketuk jam 5x berturut-turut, lalu masukkan PIN.
 */
class MainActivity : Activity() {

    private lateinit var clock: TextView
    private lateinit var adapter: AppAdapter
    private var allVisible: List<AppEntry> = emptyList()
    private var tapCount = 0
    private var lastTap = 0L

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = reload()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101418"))
            setPadding(dp(12), dp(32), dp(12), dp(12))
        }

        clock = TextView(this).apply {
            textSize = 48f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(16))
            setOnClickListener { onClockTap() }
        }
        root.addView(clock)

        val search = EditText(this).apply {
            hint = "Cari aplikasi"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setSingleLine()
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = filter(s.toString())
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        root.addView(search)

        adapter = AppAdapter()
        val grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(16)
            adapter = this@MainActivity.adapter
            setOnItemClickListener { _, _, pos, _ -> launch(this@MainActivity.adapter.getItem(pos)) }
            setOnItemLongClickListener { _, _, pos, _ ->
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + this@MainActivity.adapter.getItem(pos).pkg))
                )
                true
            }
        }
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(pkgReceiver, f)
    }

    override fun onDestroy() {
        unregisterReceiver(pkgReceiver)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        Hider.unlockedPkg = null // kembali ke Home → aplikasi terkunci dikunci lagi
        clock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        reload()
        if (Hider.kioskOn(this)) {
            Hider.immersive(this)
            Hider.startKiosk(this)
        } else if (Hider.inLockTask(this)) {
            try { stopLockTask() } catch (_: Exception) {}
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && Hider.kioskOn(this)) Hider.immersive(this)
    }

    @Deprecated("Launcher tidak boleh keluar dengan tombol Back")
    override fun onBackPressed() { /* tetap di Home */ }

    private fun reload() {
        val hidden = Hider.hiddenSet(this)
        allVisible = Hider.launchableApps(this).filter { it.pkg !in hidden }
        adapter.set(allVisible)
    }

    private fun filter(q: String) {
        adapter.set(if (q.isBlank()) allVisible else allVisible.filter { it.label.contains(q, true) })
    }

    private fun onClockTap() {
        val now = System.currentTimeMillis()
        tapCount = if (now - lastTap < 600) tapCount + 1 else 1
        lastTap = now
        if (tapCount >= 5) {
            tapCount = 0
            Hider.askPin(this) { startActivity(Intent(this, HideActivity::class.java)) }
        }
    }

    private fun launch(app: AppEntry) {
        if (Hider.isLocked(this, app.pkg) && Hider.unlockedPkg != app.pkg) {
            Hider.askPin(this) { Hider.unlockedPkg = app.pkg; open(app) }
        } else open(app)
    }

    private fun open(app: AppEntry) {
        val i = packageManager.getLaunchIntentForPackage(app.pkg)
        if (i != null) startActivity(i)
        else Toast.makeText(this, "Tidak bisa dibuka", Toast.LENGTH_SHORT).show()
    }

    inner class AppAdapter : BaseAdapter() {
        private var items: List<AppEntry> = emptyList()
        fun set(list: List<AppEntry>) { items = list; notifyDataSetChanged() }
        override fun getCount() = items.size
        override fun getItem(p: Int) = items[p]
        override fun getItemId(p: Int) = p.toLong()

        override fun getView(p: Int, convertView: View?, parent: ViewGroup?): View {
            val cell = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(ImageView(context), LinearLayout.LayoutParams(dp(52), dp(52)))
                addView(TextView(context).apply {
                    setTextColor(Color.WHITE)
                    textSize = 12f
                    gravity = Gravity.CENTER
                    maxLines = 2
                })
            }
            val app = items[p]
            (cell.getChildAt(0) as ImageView).setImageDrawable(app.icon)
            (cell.getChildAt(1) as TextView).text =
                if (Hider.isLocked(this@MainActivity, app.pkg)) "🔒 " + app.label else app.label
            return cell
        }
    }
}
