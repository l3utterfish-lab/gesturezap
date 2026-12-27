package io.github.l3utterfishlab.gesturezap

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract.Contacts
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.text.Collator
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private data class Result(val name: String, val intent: Intent, val app: ResolveInfo? = null) {
        val normalized = normalize(name)
        val key = intent.component?.flattenToString() ?: intent.data.toString()
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val pageColor = 0xff151515.toInt()
    private val surface = 0xff262626.toInt()
    private val accent = 0xfff7931a.toInt()
    private val muted = 0xffb7b7b7.toInt()
    private lateinit var query: EditText
    private lateinit var pad: GesturePad
    private lateinit var status: TextView
    private val usage by lazy { getSharedPreferences("result_usage", MODE_PRIVATE) }
    private val counts = mutableMapOf<String, Int>()
    private lateinit var contactsButton: Button
    private lateinit var adapter: ArrayAdapter<Result>
    private var entries = emptyList<Result>()
    private var matches = emptyList<Result>()
    private var generation = 0
    private var loading = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageColor)
            isFocusableInTouchMode = true
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(dp(12) + safe.left, dp(12) + safe.top,
                    dp(12) + safe.right, dp(8) + safe.bottom)
            } else {
                view.setPadding(dp(12), dp(12), dp(12), dp(8))
            }
            insets
        }
        setContentView(root)
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val title = label("⚡ GestureZap", 24, accent).apply {
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener { showAbout(this@MainActivity) }
            // Temporary: opens the handwriting diagnostic during the test versions. Not in Google Play.
            if (BuildConfig.DIAGNOSTIC) setOnLongClickListener {
                startActivity(Intent(this@MainActivity, DiagnosticActivity::class.java))
                true
            }
        }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        contactsButton = button(getString(R.string.activate_contacts)) {
            val state = getPreferences(MODE_PRIVATE)
            if (state.getBoolean("asked", false) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
            ) {
                startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)))
            } else {
                // Google Play asks for this explanation before the system permission.
                AlertDialog.Builder(this).setTitle(R.string.activate_contacts)
                    .setMessage(R.string.contacts_explanation)
                    .setNegativeButton(R.string.contacts_not_now, null)
                    .setPositiveButton(R.string.contacts_continue) { _, _ ->
                        state.edit().putBoolean("asked", true).apply()
                        requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), CONTACT_PERMISSION)
                    }.show()
            }
        }
        addSupportButton(header)
        root.addView(header, LinearLayout.LayoutParams(-1, dp(52)))
        // On its own row: next to the title it does not fit in every language.
        root.addView(contactsButton, LinearLayout.LayoutParams(-1, dp(52)))

        status = label("", 16, muted).apply {
            gravity = Gravity.CENTER
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        adapter = object : ArrayAdapter<Result>(this, android.R.layout.simple_list_item_2, android.R.id.text1) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = super.getView(position, convertView, parent)
                val result = getItem(position) ?: return row
                val name = row.findViewById<TextView>(android.R.id.text1)
                val type = row.findViewById<TextView>(android.R.id.text2)
                name.text = result.name
                name.textSize = 22f
                type.textSize = 16f
                type.text = getString(if (result.app == null) R.string.type_contact else R.string.type_app)
                val icon: Drawable? = result.app?.loadIcon(packageManager)
                    ?: getDrawable(android.R.drawable.ic_menu_myplaces)
                icon?.setBounds(0, 0, dp(28), dp(28))
                name.compoundDrawablePadding = dp(12)
                name.setCompoundDrawablesRelative(icon, null, null, null)
                type.setPaddingRelative(dp(40), 0, 0, 0)
                return row
            }
        }
        val list = ListView(this).apply {
            adapter = this@MainActivity.adapter
            divider = android.graphics.drawable.ColorDrawable(pageColor)
            dividerHeight = dp(2)
            setDrawSelectorOnTop(true)
            setOnItemClickListener { _, _, position, _ ->
                matches.getOrNull(position)?.let { result ->
                    try {
                        startActivity(result.intent)
                        val count = (counts[result.key] ?: 0) + 1
                        counts[result.key] = count
                        usage.edit().putInt(result.key, count).apply()
                    } catch (_: android.content.ActivityNotFoundException) {
                        showUnavailable()
                    } catch (_: SecurityException) {
                        showUnavailable()
                    }
                }
            }
        }
        pad = GesturePad(this, onLetter = { letter ->
            if (letter == null) {
                Toast.makeText(this, R.string.stroke_unrecognized, Toast.LENGTH_SHORT).show()
            } else {
                appendQuery(letter.toString())
                list.setSelection(0)
            }
        }, onEdit = { edit ->
            when (edit) {
                GesturePad.Edit.SPACE -> appendQuery(" ")
                GesturePad.Edit.BACKSPACE -> eraseLastCharacter()
            }
            list.setSelection(0)
        }, onScroll = list::scrollListBy).apply {
            background = rounded(surface)
            addView(list, FrameLayout.LayoutParams(-1, -1))
            addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        }
        root.addView(pad, LinearLayout.LayoutParams(-1, 0, 1f))

        query = EditText(this).apply {
            hint = getString(R.string.query_hint)
            contentDescription = getString(R.string.query_description)
            isSingleLine = true
            textSize = 26f
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            setTextColor(accent)
            setHintTextColor(muted)
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(surface)
            setText(savedInstanceState?.getString("query").orEmpty())
        }
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val erase = button("⌫") {
            pad.clear()
            eraseLastCharacter()
        }.apply { contentDescription = getString(R.string.erase_last); textSize = 22f }
        val clear = button("×") {
            pad.clear()
            query.text.clear()
            refreshResults()
        }.apply { contentDescription = getString(R.string.clear_search); textSize = 26f }
        controls.addView(query, LinearLayout.LayoutParams(0, dp(60), 1f))
        for (control in listOf(erase, clear)) {
            controls.addView(control, LinearLayout.LayoutParams(dp(56), dp(64)))
        }
        root.addView(controls, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        query.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = refreshResults()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        root.requestFocus()
        worker.execute(LetterRecognizer::warmUp)
        val state = getPreferences(MODE_PRIVATE)
        if (WELCOME && !state.getBoolean("welcomed", false)) {
            showAbout(this).setOnDismissListener { state.edit().putBoolean("welcomed", true).apply() }
        }
    }

    override fun onResume() {
        super.onResume()
        loadResults()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("query", query.text.toString())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, permissions, grants)
        if (code == CONTACT_PERMISSION) loadResults()
    }

    private fun appendQuery(value: String) {
        query.append(value)
        query.setSelection(query.length())
    }

    private fun eraseLastCharacter() {
        val text = query.text
        if (text.isNotEmpty()) {
            text.delete(Character.offsetByCodePoints(text, text.length, -1), text.length)
        }
    }

    private fun loadResults() {
        val includeContacts = checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        contactsButton.visibility = if (includeContacts) View.GONE else View.VISIBLE
        val request = ++generation
        if (!includeContacts) entries = entries.filter { it.app != null }
        loading = entries.isEmpty()
        refreshResults()
        worker.execute {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packageManager.queryIntentActivities(launcher, 0).mapNotNull { info ->
                val activity = info.activityInfo
                if (activity.packageName == packageName) return@mapNotNull null
                val component = ComponentName(activity.packageName, activity.name)
                Result(info.loadLabel(packageManager).toString(),
                    Intent(launcher).setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), info)
            }
            val collator = Collator.getInstance()
            val sortedApps = apps.sortedWith { a, b -> collator.compare(a.name, b.name) }
            postResults(request, sortedApps, waitingForContacts = includeContacts)
            if (includeContacts) {
                val combined = (apps + readContacts()).sortedWith { a, b -> collator.compare(a.name, b.name) }
                postResults(request, combined, waitingForContacts = false)
            }
        }
    }

    private fun postResults(request: Int, results: List<Result>, waitingForContacts: Boolean) {
        val savedCounts = results.associate { it.key to usage.getInt(it.key, 0) }
        runOnUiThread {
            if (!isDestroyed && request == generation) {
                for ((key, count) in savedCounts) counts.getOrPut(key) { count }
                entries = results
                loading = waitingForContacts
                refreshResults()
            }
        }
    }

    private fun readContacts(): List<Result> {
        val columns = arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY)
        return try {
            contentResolver.query(Contacts.CONTENT_URI, columns, null, null, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                        val uri = Contacts.getLookupUri(cursor.getLong(0), cursor.getString(1)) ?: continue
                        add(Result(name, Intent(Intent.ACTION_VIEW, uri)))
                    }
                }
            }.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun refreshResults() {
        val term = normalize(query.text.toString()).trim()
        matches = entries.filter { it.normalized.contains(term) }
            .sortedWith(compareByDescending<Result> { it.normalized.startsWith(term) }
                .thenByDescending { counts[it.key] ?: 0 })
        adapter.setNotifyOnChange(false)
        adapter.clear()
        adapter.addAll(matches)
        adapter.notifyDataSetChanged()
        status.visibility = if (matches.isEmpty()) View.VISIBLE else View.GONE
        status.setText(when {
            loading -> R.string.loading
            term.isEmpty() -> R.string.nothing_available
            else -> R.string.no_results
        })
    }

    private fun label(text: String, size: Int, color: Int) = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
    }

    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        backgroundTintList = ColorStateList.valueOf(surface)
        setTextColor(accent)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(12).toFloat()
    }

    private fun showUnavailable() {
        Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
        loadResults()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val CONTACT_PERMISSION = 1
    }
}
