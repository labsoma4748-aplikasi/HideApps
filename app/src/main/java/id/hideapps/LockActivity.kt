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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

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
            setBackgroundColor(Color.parseColor("#101418"))
            setPadding(dp(32), dp(32), dp(32), dp(32))
        }
        if (icon != null) root.addView(ImageView(this).apply { setImageDrawable(icon) },
            LinearLayout.LayoutParams(dp(72), dp(72)))
        root.addView(TextView(this).apply {
            text = "🔒 $label terkunci"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(16))
        })

        val pin = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "Masukkan PIN"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            textSize = 24f
        }
        root.addView(pin, LinearLayout.LayoutParams(dp(220), LinearLayout.LayoutParams.WRAP_CONTENT))

        // Cek otomatis setiap kali angka diketik
        pin.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (Hider.checkPin(this@LockActivity, s.toString())) unlock()
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        root.addView(Button(this).apply {
            text = "Buka"
            setOnClickListener {
                if (Hider.checkPin(this@LockActivity, pin.text.toString())) unlock()
                else { pin.text.clear(); Toast.makeText(context, "PIN salah", Toast.LENGTH_SHORT).show() }
            }
        })
        setContentView(root)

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
