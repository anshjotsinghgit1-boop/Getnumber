package com.getnumber.app

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*
import android.text.InputType

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("getnumber", Context.MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private var chosenContact = ""
    private var chosenPhone = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showAuth()
    }

    private fun base(title: String, subtitle: String) {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(Color.rgb(9, 14, 29))
        }
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        text("GETNUMBER", 13, Color.rgb(89, 216, 190), true)
        text(title, 30, Color.WHITE, true)
        text(subtitle, 15, Color.rgb(174, 185, 205), false)
        space(22)
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean) {
        root.addView(TextView(this).apply {
            text = value; textSize = size.toFloat(); setTextColor(color)
            if (bold) setTypeface(null, 1)
            gravity = Gravity.CENTER
            setPadding(0, 7, 0, 7)
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun field(hint: String, password: Boolean = false): EditText {
        return EditText(this).apply {
            this.hint = hint
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            textSize = 16f
            setSingleLine(true)
            inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT
            setPadding(18, 12, 18, 12)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(24, 33, 53)); cornerRadius = 18f
                setStroke(1, Color.rgb(54, 69, 94))
            }
        }.also { root.addView(it, LinearLayout.LayoutParams(-1, 58).apply { bottomMargin = 12 }) }
    }

    private fun button(label: String, action: () -> Unit) {
        root.addView(Button(this).apply {
            text = label; isAllCaps = false
            setTextColor(Color.rgb(8, 20, 31))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(89, 216, 190)); cornerRadius = 24f
            }
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(-1, 56).apply { bottomMargin = 12 })
    }

    private fun space(h: Int) { root.addView(View(this), LinearLayout.LayoutParams(1, h)) }

    private fun showAuth() {
        base("Your next number,\nmade simple.", "Create an account or sign in to request your virtual number.")
        val email = field("Email address")
        val pass = field("Password", true)
        button("Create account") {
            if (email.text.isBlank() || pass.text.length < 6) {
                toast("Enter an email and a password with at least 6 characters.")
            } else {
                prefs.edit().putString("email", email.text.toString().trim()).putString("password", pass.text.toString()).apply()
                showHome()
            }
        }
        button("Log in") {
            if (email.text.toString().trim() == prefs.getString("email", null) &&
                pass.text.toString() == prefs.getString("password", null) &&
                prefs.contains("email")) showHome()
            else toast("Account not found. Create an account first.")
        }
        text("Prototype account is stored on this device. Connect a secure authentication backend before public release.", 12, Color.LTGRAY, false)
    }

    private fun showHome() {
        base("Get your own\nvirtual number", "Welcome, " + (prefs.getString("email", "there") ?: "there"))
        text("A simple request flow to help our team review your number requirements.", 15, Color.WHITE, false)
        space(18)
        button("Get your own virtual number") { showConsent() }
        button("Log out") { showAuth() }
    }

    private fun showConsent() {
        base("Contact sharing", "Read this before continuing.")
        text("By clicking Allow, you agree to let GetNumber access the contacts you select and share their phone numbers with our administrator (@s1dh7) through Telegram. This information will be used to research and identify a suitable virtual number for your request.", 16, Color.WHITE, false)
        space(16)
        text("Only contacts you individually choose will be included. Nothing is transmitted in this prototype.", 13, Color.rgb(255, 205, 125), false)
        button("Choose a contact") {
            val intent = Intent(Intent.ACTION_PICK).apply { type = android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE }
            startActivityForResult(intent, 41)
        }
        button("Cancel") { showHome() }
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
        base("Review request", "Check the selected contact before submitting.")
        text(chosenContact, 21, Color.WHITE, true)
        text(chosenPhone, 17, Color.rgb(89, 216, 190), false)
        button("Confirm selection") {
            prefs.edit().putString("request_status", "PENDING").apply()
            showPending()
        }
        button("Choose another") { showConsent() }
    }

    private fun showPending() {
        base("Request received", "Your request is saved on this device.")
        text("PENDING REVIEW", 22, Color.rgb(255, 205, 125), true)
        text("Telegram delivery and live administrator approval are not connected yet. No contact details have been uploaded.", 15, Color.WHITE, false)
        button("Back to home") { showHome() }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
