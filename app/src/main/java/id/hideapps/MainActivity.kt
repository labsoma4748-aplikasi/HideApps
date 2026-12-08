package id.hideapps

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * Launcher (layar Home) bergaya LABSOMA.
 * - Ikon bisa diseret ke kotak mana saja (tekan lama lalu seret).
 * - Seret ikon ke tombol "Info aplikasi" di atas untuk membuka info aplikasi.
 * - Pencarian di bawah.
 * - Pintu rahasia: ketuk jam 5x lalu masukkan PIN.
 */
class MainActivity : Activity() {

    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var header: LinearLayout
    private lateinit var infoBar: TextView
    private lateinit var scroll: ScrollView
    private lateinit var grid: HomeGrid
    private lateinit var search: EditText

    private var visibleApps: List<AppEntry> = emptyList()
    private var tapCount = 0
    private var lastTap = 0L

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = reload()
    }
    // Jam Wis diperbarui tepat di pergantian menit Istiwa'
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, Waktu.sampaiMenitBerikut())
        }
    }

    private fun dp(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
        }

        // ---------- Header: jam + tanggal (atau zona "Info aplikasi" saat menyeret) ----------
        val top = FrameLayout(this)
        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(20), 0, dp(12))
        }
        clock = TextView(this).apply {
            textSize = 64f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setShadowLayer(16f, 0f, 3f, Color.argb(170, 0, 0, 0))
            setOnClickListener { onClockTap() }
        }
        date = TextView(this).apply {
            textSize = 15f
            setTextColor(Ui.TEXT_DIM)
            letterSpacing = 0.05f
            setShadowLayer(8f, 0f, 2f, Color.argb(170, 0, 0, 0))
        }
        header.addView(TextView(this).apply {
            text = "JAM WIS"
            textSize = 11f
            letterSpacing = 0.3f
            setTextColor(Color.WHITE)
            background = Ui.solid(context, Ui.ACCENT_SOFT, 10)
            setPadding(dp(10), dp(3), dp(10), dp(3))
        })
        header.addView(clock); header.addView(date)
        top.addView(header, FrameLayout.LayoutParams(-1, -2))

        infoBar = TextView(this).apply {
            text = "ⓘ  Lepaskan di sini untuk info aplikasi"
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            background = Ui.glass(context, 24, 0x40)
            visibility = View.GONE
            setOnDragListener { v, e -> onInfoDrag(v, e) }
        }
        top.addView(infoBar, FrameLayout.LayoutParams(-1, dp(56), Gravity.CENTER_VERTICAL).apply {
            setMargins(dp(8), dp(24), dp(8), 0)
        })
        content.addView(top)

        // ---------- Area ikon ----------
        grid = HomeGrid(this)
        grid.setOnDragListener { _, e -> onGridDrag(e) }
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(grid)
        }
        content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // ---------- Pencarian di bawah ----------
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.glass(context, 28, 0x30)
            setPadding(dp(18), 0, dp(8), 0)
        }
        bar.addView(ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_search)
            setColorFilter(Color.WHITE)
            alpha = 0.85f
        }, LinearLayout.LayoutParams(dp(22), dp(22)))
        search = EditText(this).apply {
            hint = "Cari aplikasi…"
            setHintTextColor(Color.argb(180, 255, 255, 255))
            setTextColor(Color.WHITE)
            textSize = 15f
            background = null
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(12), 0, dp(12), 0)
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = render()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            setOnEditorActionListener { _, _, _ ->
                // Enter = buka hasil pertama
                val first = filtered().firstOrNull()
                if (first != null) launch(first)
                true
            }
        }
        bar.addView(search, LinearLayout.LayoutParams(0, -1, 1f))
        content.addView(bar, LinearLayout.LayoutParams(-1, dp(56)).apply {
            setMargins(dp(4), dp(8), dp(4), dp(8))
        })

        val root = Ui.withWallpaper(this, content)
        setContentView(root)
        Ui.edgeToEdge(this, content, dp(8), dp(4))

        // jumlah baris minimal = tinggi layar yang tersedia
        scroll.post {
            grid.minRows = maxOf(1, scroll.height / grid.cellH)
            grid.requestLayout()
        }

        registerReceiver(pkgReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
    }

    override fun onDestroy() {
        unregisterReceiver(pkgReceiver)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        Hider.unlockedPkg = null // kembali ke Home → aplikasi terkunci dikunci lagi
        handler.removeCallbacks(tick)
        tick.run()
        reload()
        if (Hider.kioskOn(this)) {
            Hider.immersive(this)
            Hider.startKiosk(this)
        } else if (Hider.inLockTask(this)) {
            try { stopLockTask() } catch (_: Exception) {}
        }
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
        if (search.text.isNotEmpty()) search.text.clear()
        hideKeyboard()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && Hider.kioskOn(this)) Hider.immersive(this)
    }

    @Deprecated("Launcher tidak boleh keluar dengan tombol Back")
    override fun onBackPressed() {
        if (search.text.isNotEmpty()) search.text.clear()
        hideKeyboard()
    }

    private fun hideKeyboard() {
        search.clearFocus()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun updateClock() {
        val now = System.currentTimeMillis()
        clock.text = Waktu.jam(now)
        date.text = Waktu.hijriah(this, now)
    }

    // ---------- Data & posisi ----------
    private fun reload() {
        val hidden = Hider.hiddenSet(this)
        visibleApps = Hider.launchableApps(this).filter { it.pkg !in hidden }

        // Beri posisi untuk aplikasi baru / yang posisinya bentrok
        val pos = Hider.positions(this)
        val taken = HashSet<Int>()
        val needSpot = ArrayList<AppEntry>()
        for (app in visibleApps) {
            val p = pos[app.pkg]
            if (p != null && taken.add(p)) continue
            needSpot.add(app)
        }
        var next = 0
        for (app in needSpot) {
            while (next in taken) next++
            pos[app.pkg] = next; taken.add(next)
        }
        Hider.savePositions(this, pos)
        render()
    }

    private fun searching() = search.text.isNotBlank()

    private fun filtered() = visibleApps.filter { it.label.contains(search.text.toString().trim(), true) }

    private fun render() {
        grid.clear()
        if (searching()) {
            filtered().forEachIndexed { i, app -> grid.put(cellView(app), i) }
        } else {
            val pos = Hider.positions(this)
            visibleApps.forEach { app -> grid.put(cellView(app), pos[app.pkg] ?: 0) }
        }
        grid.requestLayout()
    }

    private fun savePositions() {
        val pos = Hider.positions(this)
        for ((v, c) in grid.cells) pos[(v.tag as AppEntry).pkg] = c
        Hider.savePositions(this, pos)
    }

    // ---------- Tampilan satu ikon ----------
    private fun cellView(app: AppEntry): View {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            tag = app
        }
        val icon = ImageView(this).apply { setImageDrawable(app.icon) }
        cell.addView(icon, LinearLayout.LayoutParams(dp(58), dp(58)))
        cell.addView(TextView(this).apply {
            text = if (Hider.isLocked(this@MainActivity, app.pkg)) "🔒 ${app.label}" else app.label
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(6f, 0f, 1.5f, Color.argb(200, 0, 0, 0))
            setPadding(dp(4), dp(6), dp(4), 0)
        }, LinearLayout.LayoutParams(-1, -2))

        cell.setOnClickListener { launch(app) }
        cell.setOnLongClickListener {
            if (searching()) {
                openInfo(app.pkg)
            } else {
                startDrag(cell, icon)
            }
            true
        }
        Ui.pressEffect(cell)
        return cell
    }

    // ---------- Seret & lepas ----------
    private fun startDrag(cell: View, icon: View) {
        hideKeyboard()
        infoBar.visibility = View.VISIBLE
        infoBar.alpha = 0f
        infoBar.animate().alpha(1f).setDuration(150).start()
        header.animate().alpha(0f).setDuration(150).start()
        grid.extraRow = true
        grid.requestLayout()
        cell.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        cell.startDragAndDrop(ClipData.newPlainText("pkg", (cell.tag as AppEntry).pkg),
            View.DragShadowBuilder(icon), cell, 0)
        cell.animate().alpha(0.25f).setDuration(120).start()
    }

    private fun onGridDrag(e: DragEvent): Boolean {
        val dragged = e.localState as? View ?: return false
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DRAG_LOCATION -> {
                grid.highlight = grid.cellAt(e.x, e.y)
                // gulir otomatis saat mendekati tepi atas/bawah
                val edge = dp(64)
                val relY = e.y - scroll.scrollY
                if (relY > scroll.height - edge) scroll.scrollBy(0, dp(14))
                else if (relY < edge) scroll.scrollBy(0, -dp(14))
            }
            DragEvent.ACTION_DRAG_EXITED -> grid.highlight = -1
            DragEvent.ACTION_DROP -> {
                val target = grid.cellAt(e.x, e.y)
                val from = grid.cells[dragged] ?: return true
                val other = grid.viewAt(target)
                if (other != null && other !== dragged) grid.cells[other] = from // tukar posisi
                grid.cells[dragged] = target
                savePositions()
                grid.requestLayout()
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                dragged.animate().alpha(1f).setDuration(150).start()
                grid.highlight = -1
                grid.extraRow = false
                grid.requestLayout()
                infoBar.animate().alpha(0f).setDuration(150).withEndAction {
                    infoBar.visibility = View.GONE
                    infoBar.background = Ui.glass(this, 24, 0x40)
                }.start()
                header.animate().alpha(1f).setDuration(150).start()
            }
        }
        return true
    }

    private fun onInfoDrag(v: View, e: DragEvent): Boolean {
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DRAG_ENTERED -> v.background = Ui.solid(this, Ui.ACCENT, 24)
            DragEvent.ACTION_DRAG_EXITED -> v.background = Ui.glass(this, 24, 0x40)
            DragEvent.ACTION_DROP -> {
                val app = (e.localState as? View)?.tag as? AppEntry
                if (app != null) openInfo(app.pkg)
            }
        }
        return true
    }

    // ---------- Aksi ----------
    private fun openInfo(pkg: String) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
        } catch (_: Exception) {}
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
}
