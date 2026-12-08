package id.hideapps

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView

/** Gaya tampilan bersama (warna LABSOMA, efek kaca, tombol bulat). */
object Ui {
    const val ACCENT = 0xFF3D7BFF.toInt()      // biru LABSOMA
    const val ACCENT_SOFT = 0x553D7BFF
    const val TEXT_DIM = 0xFFB8C4E0.toInt()

    private val fonts = HashMap<Int, android.graphics.Typeface>()

    /**
     * Font Nunito (bulat & tebal). File-nya diunduh otomatis saat build di GitHub
     * ke assets/fonts/Nunito.ttf. Jika tidak ada, pakai font bawaan yang tebal.
     */
    fun font(ctx: Context, weight: Int = 800): android.graphics.Typeface = fonts.getOrPut(weight) {
        val path = "fonts/Nunito.ttf"
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.graphics.Typeface.Builder(ctx.assets, path)
                    .setFontVariationSettings("'wght' $weight").build()
                    ?: throw Exception()
            } else {
                android.graphics.Typeface.create(
                    android.graphics.Typeface.createFromAsset(ctx.assets, path),
                    android.graphics.Typeface.BOLD)
            }
        } catch (_: Exception) {
            android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        }
    }

    fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    /** Latar kaca transparan dengan sudut membulat. */
    fun glass(ctx: Context, radiusDp: Int, alpha: Int = 0x33, stroke: Boolean = true) =
        GradientDrawable().apply {
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setColor(Color.argb(alpha, 255, 255, 255))
            if (stroke) setStroke(dp(ctx, 1), Color.argb(0x40, 255, 255, 255))
        }

    fun solid(ctx: Context, color: Int, radiusDp: Int) = GradientDrawable().apply {
        cornerRadius = dp(ctx, radiusDp).toFloat()
        setColor(color)
    }

    /** Bungkus konten dengan wallpaper LABSOMA (center-crop, tidak gepeng) + lapisan gelap opsional. */
    fun withWallpaper(act: Activity, content: View, dim: Int = 0): FrameLayout =
        FrameLayout(act).apply {
            addView(ImageView(act).apply {
                setImageResource(R.drawable.wallpaper)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, FrameLayout.LayoutParams(-1, -1))
            if (dim > 0) addView(View(act).apply { setBackgroundColor(Color.argb(dim, 3, 8, 24)) },
                FrameLayout.LayoutParams(-1, -1))
            addView(content, FrameLayout.LayoutParams(-1, -1))
        }

    /** Tampilan penuh sampai ke belakang status bar & navigation bar, dengan padding aman. */
    @Suppress("DEPRECATION")
    fun edgeToEdge(act: Activity, root: View, extraTop: Int = 0, extraBottom: Int = 0) {
        act.window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        root.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(
                v.paddingLeft, insets.systemWindowInsetTop + extraTop,
                v.paddingRight, insets.systemWindowInsetBottom + extraBottom
            )
            insets
        }
    }

    fun title(ctx: Context, text: String, size: Float = 22f) = TextView(ctx).apply {
        this.text = text
        textSize = size
        setTextColor(Color.WHITE)
        typeface = font(ctx, 800)
        setShadowLayer(8f, 0f, 2f, Color.argb(160, 0, 0, 0))
    }

    /** Tombol modern: bulat, biru (primary) atau kaca (secondary). */
    fun button(ctx: Context, text: String, primary: Boolean = false, onClick: () -> Unit) =
        Button(ctx).apply {
            this.text = text
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.WHITE)
            stateListAnimator = null
            background = if (primary) solid(ctx, ACCENT, 14) else glass(ctx, 14, 0x26)
            setPadding(dp(ctx, 8), 0, dp(ctx, 8), 0)
            setOnClickListener { onClick() }
        }

    fun pressEffect(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }

    fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT) =
        ViewGroup.MarginLayoutParams(w, h)

    val CENTER = Gravity.CENTER
}
