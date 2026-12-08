package id.hideapps

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Jam Wis gaya iPhone (Pilihan 2), font Nunito:
 *   [ 4:00 ] [ 50  ]  ← detik bergulir (atas)
 *            [ WIS ]  ← bawah
 * Tepi atas detik sejajar dengan atas angka menit, tepi bawah "WIS" sejajar dengan bawahnya.
 * Ukuran sesuai desain: menit 104, detik & WIS 42.
 */
class JamView(ctx: Context) : View(ctx) {

    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
    private fun dp(v: Float) = v * resources.displayMetrics.density

    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(104f); color = Color.parseColor("#F4F7FF")
        typeface = Ui.font(ctx, 800); letterSpacing = -0.04f
        setShadowLayer(dp(14f), 0f, dp(4f), Color.argb(140, 20, 60, 200))
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(42f); color = Color.WHITE
        typeface = Ui.font(ctx, 800); letterSpacing = -0.04f
    }
    private val wis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(42f); color = Color.parseColor("#9DBDFF")
        typeface = Ui.font(ctx, 800); letterSpacing = -0.024f
    }

    private var capBig = 0f
    private var capSmall = 0f
    private val sizeBig = sp(104f)
    private val sizeSmall = sp(42f)
    private var scale = 1f
    private val gap = dp(8f)
    private val pad = dp(10f) // ruang bayangan

    init { applyScale(1f) }

    /** Perkecil semua ukuran bersamaan bila jam tidak muat di lebar layar. */
    private fun applyScale(f: Float) {
        scale = f
        big.textSize = sizeBig * f
        small.textSize = sizeSmall * f
        wis.textSize = sizeSmall * f
        val r = Rect()
        big.getTextBounds("0", 0, 1, r); capBig = r.height().toFloat()
        small.getTextBounds("0", 0, 1, r); capSmall = r.height().toFloat()
    }

    private fun naturalWidth() = big.measureText(jam) + gap + rightW() + pad * 2

    private var jam = "12:00"
    private var tens = 0; private var ones = 0
    private var oldTens = 0; private var oldOnes = 0
    private var pTens = 1f; private var pOnes = 1f
    private var animT: ValueAnimator? = null
    private var animO: ValueAnimator? = null

    fun set(jamBaru: String, detik: Int) {
        val t = detik / 10; val o = detik % 10
        if (jamBaru != jam) {
            val lebarBerubah = big.measureText(jamBaru) != big.measureText(jam)
            jam = jamBaru
            if (lebarBerubah) requestLayout()
        }
        if (t != tens) { oldTens = tens; tens = t; animT = roll { pTens = it } }
        if (o != ones) { oldOnes = ones; ones = o; animO = roll { pOnes = it } }
        invalidate()
    }

    private fun roll(apply: (Float) -> Unit) = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 450
        interpolator = DecelerateInterpolator(2f)
        addUpdateListener { apply(it.animatedValue as Float); invalidate() }
        start()
    }

    private fun digitW() = small.measureText("00")
    private fun rightW() = maxOf(digitW(), wis.measureText("WIS"))

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        applyScale(1f)
        val avail = MeasureSpec.getSize(wSpec).toFloat()
        if (MeasureSpec.getMode(wSpec) != MeasureSpec.UNSPECIFIED && avail > 0) {
            val nw = naturalWidth()
            if (nw > avail) applyScale(avail / nw)
        }
        val w = naturalWidth()
        val h = capBig + pad * 2
        setMeasuredDimension(w.toInt() + 1, h.toInt() + 1)
    }

    override fun onDraw(c: Canvas) {
        val top = pad
        val bottom = pad + capBig
        // Menit
        c.drawText(jam, pad, bottom, big)
        val x = pad + big.measureText(jam) + gap

        // WIS: rata bawah dengan menit
        c.drawText("WIS", x, bottom, wis)

        // Detik bergulir: rata atas dengan menit
        val base = top + capSmall
        val row = capSmall * 1.4f
        c.save()
        c.clipRect(x - dp(2f), top - dp(3f), x + digitW() + dp(4f), top + capSmall + dp(3f))
        val wTens = small.measureText(tens.toString())
        drawRoll(c, x, base, row, oldTens, tens, pTens)
        drawRoll(c, x + wTens, base, row, oldOnes, ones, pOnes)
        c.restore()
    }

    private fun drawRoll(c: Canvas, x: Float, base: Float, row: Float, old: Int, now: Int, p: Float) {
        if (p < 1f) c.drawText(old.toString(), x, base - row * p, small)
        c.drawText(now.toString(), x, base + row * (1 - p), small)
    }

    override fun onDetachedFromWindow() {
        animT?.cancel(); animO?.cancel()
        super.onDetachedFromWindow()
    }
}
