package id.hideapps

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.DragEvent
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.*

/**
 * Launcher LABSOMA (desain Pilihan 2).
 * - Atas: tanggal Hijriah, lalu Jam Wis 12 jam + detik bergulir + "WIS".
 * - Tengah/bawah: ikon aplikasi, bisa diseret ke kotak mana saja.
 * - Paling bawah: dok kaca berisi 4 aplikasi (tanpa nama).
 * - Seret ikon ke "Info aplikasi" (muncul di atas saat menyeret) untuk info aplikasi.
 * - Pintu rahasia: ketuk jam 5x lalu masukkan PIN.
 */
class MainActivity : Activity() {

    companion object { const val DOCK = 10_000 } // posisi >= DOCK = slot dok

    private lateinit var jamView: JamView
    private lateinit var date: TextView
    private lateinit var header: LinearLayout
    private lateinit var infoBar: TextView
    private lateinit var scroll: ScrollView
    private lateinit var grid: HomeGrid
    private lateinit var dock: HomeGrid

    private var visibleApps: List<AppEntry> = emptyList()
    private var tapCount = 0
    private var lastTap = 0L

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = reload()
    }

    // Jam diperbarui tepat di setiap pergantian detik Wis
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, Waktu.sampaiDetikBerikut())
        }
    }

    private fun dp(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
        }

        // ---------- Header: tanggal Hijriah + Jam Wis ----------
        val top = FrameLayout(this)
        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(18), 0, dp(8))
        }
        date = TextView(this).apply {
            textSize = 18f
            setTextColor(Color.parseColor("#E8EEFF"))
            typeface = Ui.font(context, 700)
            gravity = Gravity.CENTER
            setShadowLayer(8f, 0f, 2f, Color.argb(160, 0, 0, 0))
            setOnClickListener { onClockTap() }
        }
        jamView = JamView(this).apply { setOnClickListener { onClockTap() } }
        header.addView(date)
        header.addView(jamView, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2) })
        top.addView(header, FrameLayout.LayoutParams(-1, -2))

        infoBar = TextView(this).apply {
            text = "Lepaskan di sini untuk info aplikasi"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Ui.font(context, 700)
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
        grid = HomeGrid(this, offset = 0, cellHdp = 100)
        grid.setOnDragListener { _, e -> onGridDrag(grid, e) }
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(grid)
        }
        content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // ---------- Dok kaca ----------
        dock = HomeGrid(this, offset = DOCK, cellHdp = 86, maxRows = 1)
        dock.background = Ui.glass(this, 30, 0x24)
        dock.setOnDragListener { _, e -> onGridDrag(dock, e) }
        content.addView(dock, LinearLayout.LayoutParams(-1, dp(86)).apply {
            setMargins(dp(6), dp(8), dp(6), dp(10))
        })

        setContentView(Ui.withWallpaper(this, content))
        Ui.edgeToEdge(this, content, dp(8), dp(4))

        // jumlah baris minimal = tinggi area yang tersedia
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
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && Hider.kioskOn(this)) Hider.immersive(this)
    }

    @Deprecated("Launcher tidak boleh keluar dengan tombol Back")
    override fun onBackPressed() { /* tetap di Home */ }

    private fun updateClock() {
        val now = System.currentTimeMillis()
        jamView.set(Waktu.jam(now), Waktu.detik(now))
        val tgl = Waktu.hijriah(this, now)
        if (date.text != tgl) date.text = tgl
    }

    // ---------- Data & posisi ----------
    private fun reload() {
        val hidden = Hider.hiddenSet(this)
        visibleApps = Hider.launchableApps(this).filter { it.pkg !in hidden }

        // Beri posisi untuk aplikasi baru / yang posisinya bentrok: dok dulu (4 slot), lalu grid.
        val pos = Hider.positions(this)
        val firstRun = pos.isEmpty()
        val taken = HashSet<Int>()
        val needSpot = ArrayList<AppEntry>()
        for (app in visibleApps) {
            val p = pos[app.pkg]
            if (p != null && taken.add(p)) continue
            needSpot.add(app)
        }
        var next = 0
        for (app in needSpot) {
            val dockFree = (0 until 4).map { DOCK + it }.firstOrNull { it !in taken }
            if (firstRun && dockFree != null) {
                pos[app.pkg] = dockFree; taken.add(dockFree); continue
            }
            while (next in taken) next++
            pos[app.pkg] = next; taken.add(next)
        }
        Hider.savePositions(this, pos)
        render(pos)
    }

    private fun render(pos: Map<String, Int> = Hider.positions(this)) {
        grid.clear(); dock.clear()
        for (app in visibleApps) {
            val p = pos[app.pkg] ?: continue
            if (p >= DOCK) dock.put(cellView(app, showLabel = false), p - DOCK)
            else grid.put(cellView(app, showLabel = true), p)
        }
        grid.requestLayout(); dock.requestLayout()
    }

    private fun savePositions() {
        val pos = Hider.positions(this)
        for (g in listOf(grid, dock))
            for ((v, c) in g.cells) pos[(v.tag as AppEntry).pkg] = g.offset + c
        Hider.savePositions(this, pos)
    }

    // ---------- Tampilan satu ikon ----------
    private fun cellView(app: AppEntry, showLabel: Boolean): View {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            tag = app
            contentDescription = app.label
        }
        val iconBox = FrameLayout(this)
        val icon = ImageView(this).apply { setImageDrawable(app.icon) }
        iconBox.addView(icon, FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER))
        if (Hider.isLocked(this, app.pkg)) {
            iconBox.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_lock_badge)
                scaleType = ImageView.ScaleType.CENTER
                background = Ui.solid(context, Ui.ACCENT, 10)
                elevation = dp(3).toFloat()
            }, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP or Gravity.END))
        }
        cell.addView(iconBox, LinearLayout.LayoutParams(dp(66), dp(64)))
        if (showLabel) cell.addView(TextView(this).apply {
            text = app.label
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Ui.font(context, 700)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(6f, 0f, 1.5f, Color.argb(200, 0, 0, 0))
            setPadding(dp(4), dp(2), dp(4), 0)
        }, LinearLayout.LayoutParams(-1, -2))

        cell.setOnClickListener { launch(app) }
        cell.setOnLongClickListener { startDrag(cell, icon); true }
        Ui.pressEffect(cell)
        return cell
    }

    // ---------- Seret & lepas (antar grid dan dok) ----------
    private fun startDrag(cell: View, icon: View) {
        infoBar.visibility = View.VISIBLE
        infoBar.alpha = 0f
        infoBar.animate().alpha(1f).setDuration(150).start()
        header.animate().alpha(0f).setDuration(150).start()
        grid.extraRow = true
        grid.requestLayout()
        cell.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        cell.startDragAndDrop(ClipData.newPlainText("pkg", (cell.tag as AppEntry).pkg),
            View.DragShadowBuilder(icon), cell, 0)
        cell.animate().alpha(0.25f).setDuration(120).start()
    }

    private fun ownerOf(v: View): HomeGrid? = when {
        grid.cells.containsKey(v) -> grid
        dock.cells.containsKey(v) -> dock
        else -> null
    }

    private fun onGridDrag(target: HomeGrid, e: DragEvent): Boolean {
        val dragged = e.localState as? View ?: return false
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DRAG_LOCATION -> {
                target.highlight = target.cellAt(e.x, e.y)
                if (target === grid) {
                    // gulir otomatis saat mendekati tepi atas/bawah
                    val edge = dp(64)
                    val relY = e.y - scroll.scrollY
                    if (relY > scroll.height - edge) scroll.scrollBy(0, dp(14))
                    else if (relY < edge) scroll.scrollBy(0, -dp(14))
                }
            }
            DragEvent.ACTION_DRAG_EXITED -> target.highlight = -1
            DragEvent.ACTION_DROP -> {
                val source = ownerOf(dragged) ?: return true
                val from = source.cells[dragged] ?: return true
                val to = target.cellAt(e.x, e.y)
                val other = target.viewAt(to)
                if (other === dragged) return true

                // Ikon yang tertimpa pindah ke tempat asal ikon yang diseret (tukar posisi)
                if (other != null) {
                    target.take(other)
                    val app = other.tag as AppEntry
                    source.put(cellView(app, showLabel = source === grid).also { it.alpha = 1f }, from)
                }
                source.take(dragged)
                val app = dragged.tag as AppEntry
                target.put(cellView(app, showLabel = target === grid), to)
                savePositions()
                grid.requestLayout(); dock.requestLayout()
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                dragged.animate().alpha(1f).setDuration(150).start()
                target.highlight = -1
                if (target === grid) {
                    grid.extraRow = false
                    grid.requestLayout()
                    infoBar.animate().alpha(0f).setDuration(150).withEndAction {
                        infoBar.visibility = View.GONE
                        infoBar.background = Ui.glass(this, 24, 0x40)
                    }.start()
                    header.animate().alpha(1f).setDuration(150).start()
                }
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
