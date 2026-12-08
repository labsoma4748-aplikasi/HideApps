package id.hideapps

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup

/**
 * Grid layar utama: setiap ikon punya nomor kotak sendiri (boleh ada kotak kosong),
 * sehingga ikon bisa diseret ke posisi mana saja.
 */
class HomeGrid(ctx: Context, val offset: Int = 0, cellHdp: Int = 108, val maxRows: Int = 0) : ViewGroup(ctx) {

    val cols = 4
    var minRows = 5
    var extraRow = false            // saat menyeret, sediakan 1 baris kosong ekstra di bawah
    val cellH = Ui.dp(ctx, cellHdp)
    private var cellW = 1

    /** View ikon → nomor kotak. */
    val cells = LinkedHashMap<View, Int>()

    var highlight = -1
        set(v) { if (field != v) { field = v; invalidate() } }

    private val hlFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val hlStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.ACCENT; style = Paint.Style.STROKE; strokeWidth = Ui.dp(ctx, 2).toFloat()
    }

    init { setWillNotDraw(false) }

    fun put(v: View, cell: Int) {
        cells[v] = cell
        addView(v)
    }

    /** Lepas satu ikon (dipindah ke grid lain). */
    fun take(v: View) { cells.remove(v); removeView(v) }

    fun capacity() = if (maxRows > 0) maxRows * cols else Int.MAX_VALUE

    fun clear() { cells.clear(); removeAllViews() }

    fun cellAt(x: Float, y: Float): Int {
        val col = (x / cellW).toInt().coerceIn(0, cols - 1)
        var row = (y / cellH).toInt().coerceAtLeast(0)
        if (maxRows > 0) row = row.coerceAtMost(maxRows - 1)
        return row * cols + col
    }

    fun viewAt(cell: Int): View? = cells.entries.firstOrNull { it.value == cell }?.key

    private fun rows(): Int {
        val used = (cells.values.maxOrNull() ?: -1) / cols + 1
        if (maxRows > 0) return maxRows
        return maxOf(minRows, used) + if (extraRow) 1 else 0
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        cellW = maxOf(1, w / cols)
        val cw = MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY)
        val ch = MeasureSpec.makeMeasureSpec(cellH, MeasureSpec.EXACTLY)
        for (i in 0 until childCount) getChildAt(i).measure(cw, ch)
        setMeasuredDimension(w, rows() * cellH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            val c = cells[v] ?: 0
            val x = (c % cols) * cellW
            val y = (c / cols) * cellH
            v.layout(x, y, x + cellW, y + cellH)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (highlight < 0) return
        val pad = Ui.dp(context, 6).toFloat()
        val x = (highlight % cols) * cellW.toFloat()
        val y = (highlight / cols) * cellH.toFloat()
        val r = RectF(x + pad, y + pad, x + cellW - pad, y + cellH - pad)
        val rad = Ui.dp(context, 20).toFloat()
        canvas.drawRoundRect(r, rad, rad, hlFill)
        canvas.drawRoundRect(r, rad, rad, hlStroke)
    }
}
