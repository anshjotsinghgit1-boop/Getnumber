package com.getnumber.app

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import android.text.InputType

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("getnumber", Context.MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private var chosenContact = ""
    private var chosenPhone = ""
    private val bg = Color.rgb(8, 13, 27)
    private val panel = Color.rgb(19, 28, 47)
    private val mint = Color.rgb(83, 218, 190)
    private val muted = Color.rgb(166, 180, 202)
    private val white = Color.rgb(246, 249, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        showSplash()
    }

    private fun showSplash() {
        val splash = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(30, 30, 30, 30)
            setBackgroundColor(bg)
        }
        val mark = TextView(this).apply {
            text = "G"
            textSize = 38f
            setTextColor(bg)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = rounded(mint, 28f)
        }
        splash.addView(mark, LinearLayout.LayoutParams(86, 86))
        val name = TextView(this).apply {
            text = "GETNUMBER"
            textSize = 21f
            letterSpacing = .12f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 22, 0, 5)
        }
        splash.addView(name)
        splash.addView(label("Your next number, made simple.", 14, muted, false))
        val loading = ProgressBar(this).apply {
            indeterminateTintList = android.content.res.ColorStateList.valueOf(mint)
        }
        splash.addView(loading, LinearLayout.LayoutParams(34, 34).apply { topMargin = 34 })
        setContentView(splash)
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing) {
                if (prefs.contains("email")) showHome() else showAuth()
            }
        }, 2200)
    }

    private fun rounded(color: Int, radius: Float, stroke: Int = Color.TRANSPARENT): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            if (stroke != Color.TRANSPARENT) setStroke(1, stroke)
        }

    private fun base(eyebrow: String, title: String, subtitle: String) {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL
            setPadding(22, 24, 22, 30)
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
            clipToPadding = false
            addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        setContentView(scroll)

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 2, 0, 22)
        }
        val logo = TextView(this).apply {
            text = "G"
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(bg)
            gravity = Gravity.CENTER
            background = rounded(mint, 15f)
        }
        top.addView(logo, LinearLayout.LayoutParams(42, 42))
        val brand = TextView(this).apply {
            text = "GETNUMBER"
            textSize = 15f
            letterSpacing = .1f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(white)
            setPadding(12, 0, 0, 0)
        }
        top.addView(brand)
        val spacer = View(this)
        top.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        val tag = TextView(this).apply {
            text = "BETA"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(mint)
            setPadding(12, 7, 12, 7)
            background = rounded(Color.rgb(20, 62, 62), 30f)
        }
        top.addView(tag)
        root.addView(top, LinearLayout.LayoutParams(-1, -2))

        val kicker = label(eyebrow.uppercase(), 11, mint, true)
        kicker.letterSpacing = .16f
        kicker.gravity = Gravity.START
        root.addView(kicker, LinearLayout.LayoutParams(-1, -2))
        val heading = label(title, 31, white, true)
        heading.gravity = Gravity.START
        heading.setPadding(0, 8, 0, 8)
        root.addView(heading, LinearLayout.LayoutParams(-1, -2))
        val desc = label(subtitle, 15, muted, false)
        desc.gravity = Gravity.START
        desc.setLineSpacing(3f, 1f)
        root.addView(desc, LinearLayout.LayoutParams(-1, -2))
        space(24)
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 5, 0, 5)
        }

    private fun sectionCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 18)
            background = rounded(panel, 24f, Color.rgb(39, 53, 77))
        }
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = 16
        })
        return card
    }

    private fun field(parent: LinearLayout, title: String, hint: String, password: Boolean = false): EditText {
        parent.addView(label(title, 13, muted, true).apply { gravity = Gravity.START })
        val input = EditText(this).apply {
            this.hint = hint
            setHintTextColor(Color.rgb(112, 127, 151))
            setTextColor(white)
            textSize = 15f
            setSingleLine(true)
            inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                        else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setPadding(16, 12, 16, 12)
            background = rounded(Color.rgb(11, 19, 35), 14f, Color.rgb(49, 65, 91))
        }
        parent.addView(input, LinearLayout.LayoutParams(-1, 54).apply { topMargin = 7; bottomMargin = 14 })
        return input
    }

    private fun actionButton(parent: LinearLayout, title: String, primary: Boolean = true, action: () -> Unit) {
        val b = TextView(this).apply {
            text = title
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (primary) bg else white)
            background = rounded(if (primary) mint else Color.rgb(31, 43, 65), 16f,
                if (primary) Color.TRANSPARENT else Color.rgb(57, 73, 99))
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        parent.addView(b, LinearLayout.LayoutParams(-1, 54).apply { bottomMargin = 11 })
    }

    private fun button(title: String, primary: Boolean = true, action: () -> Unit) {
        actionButton(root, title, primary, action)
    }

    private fun space(height: Int) {
        root.addView(View(this), LinearLayout.LayoutParams(1, height))
    }

    private fun showAuth() {
        base("WELCOME TO GETNUMBER", "Your next number,\nmade simple.", "Create an account or sign in to request your virtual number.")
        val card = sectionCard()
        val email = field(card, "EMAIL ADDRESS", "name@example.com")
        val pass = field(card, "PASSWORD", "At least 6 characters", true)
        actionButton(card, "Create account") {
            val address = email.text.toString().trim()
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches() || pass.text.length < 6) {
                toast("Enter a valid email and a password with at least 6 characters.")
            } else {
                prefs.edit().putString("email", address).putString("password", pass.text.toString()).apply()
                showHome()
            }
        }
        actionButton(card, "I already have an account · Log in", false) {
            if (email.text.toString().trim() == prefs.getString("email", null) &&
                pass.text.toString() == prefs.getString("password", null) && prefs.contains("email")) {
                showHome()
            } else toast("Account not found. Check your details or create an account.")
        }
        textNote("DEMO MODE", "Accounts are currently stored on this device. Secure server authentication must be connected before public release.")
    }

    private fun textNote(title: String, message: String) {
        val note = sectionCard()
        note.addView(label(title, 11, mint, true).apply { gravity = Gravity.START })
        note.addView(label(message, 13, muted, false).apply { gravity = Gravity.START; setLineSpacing(3f, 1f) })
    }

    private fun showHome() {
        base("YOUR ACCOUNT", "Get your own\nvirtual number.", "Welcome back, " + (prefs.getString("email", "there") ?: "there") + ".")
        val card = sectionCard()
        card.addView(label("YOUR NEXT STEP", 11, mint, true).apply { gravity = Gravity.START })
        card.addView(label("Start a number request", 20, white, true).apply { gravity = Gravity.START; setPadding(0, 8, 0, 5) })
        card.addView(label("Choose one contact you'd like our team to use while reviewing your request.", 14, muted, false).apply { gravity = Gravity.START })
        actionButton(card, "Start request  →") { showConsent() }
        button("Log out", false) { showAuth() }
    }

    private fun showConsent() {
        base("PRIVACY & PERMISSION", "Your contacts,\nyour choice.", "Please read how contact information is used before continuing.")
        val card = sectionCard()
        card.addView(label("CONTACT INFORMATION NOTICE", 11, mint, true).apply { gravity = Gravity.START })
        card.addView(label("If you agree, GetNumber will let you choose contact details to include with your virtual-number request. The selected contact's name and phone number will be sent securely to our GetNumber service and made available to the administrator (@s1dh7) for review.", 15, white, false).apply {
            gravity = Gravity.START; setLineSpacing(4f, 1f); setPadding(0, 10, 0, 12)
        })
        card.addView(label("Only contacts you deliberately select are included. Your full address book is not copied or uploaded. Do not select or share anyone's information unless you are authorised to do so. You can decline and continue using the app without sharing contacts.", 13, muted, false).apply {
            gravity = Gravity.START; setLineSpacing(3f, 1f); setPadding(0, 0, 0, 12)
        })
        button("I Agree — continue") {
            prefs.edit().putBoolean("contact_sharing_consent", true).apply()
            val intent = Intent(Intent.ACTION_PICK).apply {
                type = android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
            }
            startActivityForResult(intent, 41)
        }
        button("I Don't Agree", false) {
            prefs.edit().putBoolean("contact_sharing_consent", false).apply()
            toast("No contacts will be accessed or shared.")
            showHome()
        }
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == Activity.RESULT_OK && data?.data != null) {
            val cursor = contentResolver.query(data.data!!, arrayOf(
                android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
            ), null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    chosenContact = it.getString(0) ?: "Selected contact"
                    chosenPhone = it.getString(1) ?: ""
                }
            }
            showReview()
        }
    }

    private fun showReview() {
        base("FINAL CHECK", "Review your request.", "Make sure this is the contact you intended to select.")
        val card = sectionCard()
        card.addView(label("SELECTED CONTACT", 11, mint, true).apply { gravity = Gravity.START })
        card.addView(label(chosenContact, 21, white, true).apply { gravity = Gravity.START; setPadding(0, 10, 0, 3) })
        card.addView(label(chosenPhone, 16, muted, false).apply { gravity = Gravity.START })
        val consent = CheckBox(this).apply {
            text = "I agree to share this selected contact with the GetNumber administrator for this request."
            textSize = 13f
            setTextColor(white)
            buttonTintList = android.content.res.ColorStateList.valueOf(mint)
            setPadding(0, 12, 0, 12)
        }
        card.addView(consent)
        button("Confirm selected contact") {
            if (!consent.isChecked) toast("Please confirm consent before continuing.")
            else {
                prefs.edit().putString("request_status", "PENDING").apply()
                showPending()
            }
        }
        button("Choose another contact", false) { showConsent() }
    }

    private fun showPending() {
        base("REQUEST STATUS", "Request saved.", "Your selection has been saved in this prototype.")
        val card = sectionCard()
        card.addView(label("PENDING REVIEW", 21, mint, true))
        card.addView(label("Selected contact: $chosenContact", 14, white, false))
        card.addView(label("Telegram delivery and live administrator approval are not connected yet. No contact details have been uploaded.", 13, muted, false).apply {
            setPadding(0, 12, 0, 4); setLineSpacing(3f, 1f)
        })
        button("Back to home") { showHome() }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
