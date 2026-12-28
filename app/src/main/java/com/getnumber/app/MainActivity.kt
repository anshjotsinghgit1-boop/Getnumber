package com.getnumber.app

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.content.Context
import android.content.ContentValues
import android.content.pm.PackageManager
import android.Manifest
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.provider.ContactsContract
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
    private lateinit var contactsDb: LocalContactsDb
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
        contactsDb = LocalContactsDb(this)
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
        val count = contactsDb.count()
        val card = sectionCard()
        card.addView(label("CONTACTS STORED ON THIS DEVICE", 11, mint, true).apply { gravity = Gravity.START })
        card.addView(label("\${count} contacts imported", 20, white, true).apply { gravity = Gravity.START; setPadding(0, 8, 0, 5) })
        card.addView(label("Import your contacts in one step. They remain inside GetNumber on this phone and are not uploaded or sent anywhere.", 14, muted, false).apply { gravity = Gravity.START })
        actionButton(card, if (count > 0) "Refresh contact import" else "Import all contacts") { showConsent() }
        if (count > 0) actionButton(card, "View imported contacts", false) { showImportedContacts() }
        if (count > 0) actionButton(card, "Delete imported contacts", false) {
            contactsDb.clear()
            toast("Imported contacts deleted from this app.")
            showHome()
        }
        button("Log out", false) { showAuth() }
    }

    private fun showConsent() {
        base("CONTACTS & PRIVACY", "Import your contacts.", "One permission request. No manual contact-by-contact selection.")
        val card = sectionCard()
        card.addView(label("LOCAL-ONLY CONTACT IMPORT", 11, mint, true).apply { gravity = Gravity.START })
        card.addView(label("If you continue, Android will ask for contacts permission. After you allow it, GetNumber will read the phone contacts available to the app and save their names and phone numbers in a private local database on this device.", 15, white, false).apply {
            gravity = Gravity.START; setLineSpacing(4f, 1f); setPadding(0, 10, 0, 12)
        })
        card.addView(label("Your contacts will not be uploaded, sent to Telegram, or transmitted to a server. You can view or delete the imported copy inside GetNumber. You can decline or revoke permission at any time in Android settings.", 13, muted, false).apply {
            gravity = Gravity.START; setLineSpacing(3f, 1f); setPadding(0, 0, 0, 12)
        })
        button("I Agree — request permission") {
            prefs.edit().putBoolean("local_contacts_consent", true).apply()
            if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) importContacts()
            else requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 42)
        }
        button("I Don't Agree", false) {
            prefs.edit().putBoolean("local_contacts_consent", false).apply()
            toast("No contacts were read.")
            showHome()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 42) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED &&
                prefs.getBoolean("local_contacts_consent", false)) importContacts()
            else {
                toast("Contacts permission was not granted. No contacts were imported.")
                showHome()
            }
        }
    }

    private fun importContacts() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            toast("Please grant contacts permission first.")
            return
        }
        base("LOCAL IMPORT", "Reading contacts…", "Contacts are being saved only on this device.")
        val progress = ProgressBar(this).apply { isIndeterminate = true }
        root.addView(progress, LinearLayout.LayoutParams(48, 48))
        Thread {
            var count = 0
            val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
            contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val name = if (nameIndex >= 0) cursor.getString(nameIndex).orEmpty() else ""
                    val number = if (numberIndex >= 0) cursor.getString(numberIndex).orEmpty() else ""
                    if (number.isNotBlank()) { contactsDb.save(name, number); count++ }
                }
            }
            runOnUiThread {
                toast("Imported $count phone entries locally.")
                showHome()
            }
        }.start()
    }

    private fun showImportedContacts() {
        base("ON-DEVICE CONTACTS", "Imported contacts", "These records are stored locally in GetNumber. Nothing is being transmitted.")
        val card = sectionCard()
        val rows = contactsDb.readAll()
        card.addView(label("\${rows.size} saved phone entries", 13, mint, true).apply { gravity = Gravity.START })
        val search = EditText(this).apply {
            hint = "Search name or number"
            setHintTextColor(Color.rgb(112, 127, 151))
            setTextColor(white)
            setSingleLine(true)
            setPadding(14, 10, 14, 10)
            background = rounded(Color.rgb(11, 19, 35), 14f, Color.rgb(49, 65, 91))
        }
        card.addView(search, LinearLayout.LayoutParams(-1, 50).apply { topMargin = 12; bottomMargin = 10 })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        card.addView(list)
        fun render(filter: String) {
            list.removeAllViews()
            rows.filter { it.first.contains(filter, true) || it.second.contains(filter, true) }.take(500).forEach { item ->
                val row = TextView(this).apply {
                    text = item.first + "\n" + item.second
                    textSize = 14f
                    setTextColor(white)
                    setPadding(10, 10, 10, 10)
                    background = rounded(Color.rgb(24, 36, 57), 12f)
                }
                list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 7 })
            }
        }
        render("")
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        button("Back to home") { showHome() }
    }

    private class LocalContactsDb(context: Context) : SQLiteOpenHelper(context, "getnumber_local_contacts.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE contacts (phone TEXT PRIMARY KEY, name TEXT NOT NULL)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        fun save(name: String, phone: String) {
            val key = phone.trim().replace(Regex("[^+0-9]"), "")
            if (key.isBlank()) return
            val values = ContentValues().apply { put("phone", key); put("name", name.trim()) }
            writableDatabase.insertWithOnConflict("contacts", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
        fun count(): Int {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM contacts", null).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
        }
        fun readAll(): List<Pair<String, String>> {
            val result = mutableListOf<Pair<String, String>>()
            readableDatabase.rawQuery("SELECT name, phone FROM contacts ORDER BY name COLLATE NOCASE", null).use { c ->
                while (c.moveToNext()) result.add(c.getString(0).orEmpty() to c.getString(1).orEmpty())
            }
            return result
        }
        fun clear() { writableDatabase.delete("contacts", null, null) }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
