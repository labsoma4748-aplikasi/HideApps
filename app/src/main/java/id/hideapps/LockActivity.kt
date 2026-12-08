package id.hideapps

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** Layar kunci (PIN) yang muncul saat aplikasi terkunci dibuka. */
class LockActivity : Activity() {

    companion object {
        const val EXTRA_PKG = "pkg"
    }

    private var pkg: String = ""

    private fun dp(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pkg = intent.getStringExtra(EXTRA_PKG) ?: run { finish(); return }

        val pm = packageManager
        val (label, icon) = try {
            val ai = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(ai).toString() to pm.getApplicationIcon(ai)
        } catch (_: Exception) { pkg to null }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
        }
        // Kartu kaca di tengah
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = Ui.glass(context, 28, 0x26)
            setPadding(dp(24), dp(28), dp(24), dp(24))
        }
        root.addView(card, LinearLayout.LayoutParams(-1, -2))
        if (icon != null) card.addView(ImageView(this).apply { setImageDrawable(icon) },
            LinearLayout.LayoutParams(dp(72), dp(72)))
        card.addView(Ui.title(this, label, 20f).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(2))
        })
        card.addView(TextView(this).apply {
            text = "🔒 Aplikasi ini terkunci"
            textSize = 13f
            setTextColor(Ui.TEXT_DIM)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(18))
        })

        val pin = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "Masukkan PIN"
            setHintTextColor(Color.argb(150, 255, 255, 255))
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            textSize = 24f
            letterSpacing = 0.4f
            background = Ui.glass(context, 18, 0x22)
        }
        card.addView(pin, LinearLayout.LayoutParams(-1, dp(58)))

        // Cek otomatis setiap kali angka diketik
        pin.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (Hider.checkPin(this@LockActivity, s.toString())) unlock()
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        card.addView(Ui.button(this, "Buka", primary = true) {
            if (Hider.checkPin(this@LockActivity, pin.text.toString())) unlock()
            else {
                pin.text.clear()
                pin.animate().translationX(dp(12).toFloat()).setDuration(50).withEndAction {
                    pin.animate().translationX(-dp(12).toFloat()).setDuration(50).withEndAction {
                        pin.animate().translationX(0f).setDuration(50).start()
                    }.start()
                }.start()
                Toast.makeText(this, "PIN salah", Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(14) })
        card.addView(ImageView(this).apply { setImageResource(R.drawable.logo); alpha = 0.9f },
            LinearLayout.LayoutParams(dp(40), dp(40)).apply { topMargin = dp(20) })
        setContentView(Ui.withWallpaper(this, root, dim = 120))

        pin.requestFocus()
        pin.postDelayed({
            getSystemService(InputMethodManager::class.java)
                .showSoftInput(pin, InputMethodManager.SHOW_IMPLICIT)
        }, 200)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && Hider.kioskOn(this)) Hider.immersive(this)
    }

    private fun unlock() {
        Hider.unlockedPkg = pkg
        finish()
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    @Deprecated("Back = kembali ke Home, bukan ke aplikasi terkunci")
    override fun onBackPressed() = goHome()

    override fun onUserLeaveHint() {
        // Tombol Home ditekan saat layar kunci tampil → tutup layar kunci
        if (Hider.unlockedPkg != pkg) finish()
    }
}
