package io.github.l3utterfishlab.gesturezap

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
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
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private data class Result(val name: String, val intent: Intent, val contact: Boolean) {
        val normalized = normalize(name)
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val background = 0xff10161e.toInt()
    private val surface = 0xff202b39.toInt()
    private val accent = 0xff73f2c2.toInt()
    private val muted = 0xffaebccc.toInt()
    private lateinit var query: EditText
    private lateinit var pad: GesturePad
    private lateinit var status: TextView
    private lateinit var contactsButton: Button
    private lateinit var adapter: ArrayAdapter<String>
    private var entries = emptyList<Result>()
    private var matches = emptyList<Result>()
    private var generation = 0
    private var loading = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(background)
            isFocusableInTouchMode = true
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(dp(20) + safe.left, dp(12) + safe.top,
                    dp(20) + safe.right, dp(8) + safe.bottom)
            } else {
                view.setPadding(dp(20), dp(12), dp(20), dp(8))
            }
            insets
        }
        setContentView(root)
        val padHeight = if (resources.configuration.screenHeightDp < 510) 100 else 162

        root.addView(label("GestureZap", 30, Color.WHITE).apply {
            setTypeface(typeface, Typeface.BOLD)
        })
        root.addView(label("Aplicaciones y contactos", 15, muted))

        query = EditText(this).apply {
            hint = "Buscar por nombre"
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(surface)
            setText(savedInstanceState?.getString("query").orEmpty())
        }
        root.addView(query, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) })
        pad = GesturePad(this) { letter ->
            if (letter == null) {
                status.text = "Trazo sin reconocer. Prueba otra vez."
            } else {
                query.append(letter.toString())
                query.setSelection(query.length())
            }
        }.apply {
            background = rounded(surface)
        }
        root.addView(pad, LinearLayout.LayoutParams(-1, dp(padHeight)).apply { topMargin = dp(10) })

        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val erase = button("Borrar letra") {
            pad.clear()
            val text = query.text
            if (text.isNotEmpty()) text.delete(Character.offsetByCodePoints(text, text.length, -1), text.length)
        }
        val clear = button("Limpiar") {
            pad.clear()
            query.text.clear()
            refreshResults()
        }
        contactsButton = button("Activar contactos") {
            val state = getPreferences(MODE_PRIVATE)
            if (state.getBoolean("asked", false) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
            ) {
                startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)))
            } else {
                state.edit().putBoolean("asked", true).apply()
                requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), CONTACT_PERMISSION)
            }
        }
        for (control in listOf(erase, clear, contactsButton)) {
            controls.addView(control, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(controls)

        status = label("", 14, muted).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(status)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1)
        val list = ListView(this).apply {
            adapter = this@MainActivity.adapter
            setOnItemClickListener { _, _, position, _ ->
                matches.getOrNull(position)?.let { result ->
                    try {
                        startActivity(result.intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        showUnavailable()
                    } catch (_: SecurityException) {
                        showUnavailable()
                    }
                }
            }
        }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        query.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = refreshResults()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        root.requestFocus()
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

    private fun loadResults() {
        val includeContacts = checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        contactsButton.visibility = if (includeContacts) View.GONE else View.VISIBLE
        val request = ++generation
        entries = emptyList()
        loading = true
        refreshResults()
        worker.execute {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packageManager.queryIntentActivities(launcher, 0).mapNotNull { info ->
                val activity = info.activityInfo
                if (activity.packageName == packageName) return@mapNotNull null
                val component = ComponentName(activity.packageName, activity.name)
                Result(info.loadLabel(packageManager).toString(),
                    Intent(launcher).setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), false)
            }
            val combined = apps + if (includeContacts) readContacts() else emptyList()
            val collator = Collator.getInstance()
            val sorted = combined.sortedWith { a, b -> collator.compare(a.name, b.name) }
            runOnUiThread {
                if (!isDestroyed && request == generation) {
                    entries = sorted
                    loading = false
                    refreshResults()
                }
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
                        add(Result(name, Intent(Intent.ACTION_VIEW, uri), true))
                    }
                }
            }.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun refreshResults() {
        val term = normalize(query.text.toString().trim())
        val filtered = entries.filter { it.normalized.contains(term) }
        matches = if (term.isEmpty()) filtered else filtered.sortedByDescending {
            it.normalized.startsWith(term)
        }
        adapter.setNotifyOnChange(false)
        adapter.clear()
        adapter.addAll(matches.map { result ->
            result.name + if (result.contact) " · Contacto" else " · Aplicación"
        })
        adapter.notifyDataSetChanged()
        status.text = when {
            loading -> "Cargando…"
            matches.isEmpty() -> "Sin resultados"
            matches.size == 1 -> "1 resultado"
            else -> "${matches.size} resultados"
        }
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
        Toast.makeText(this, "No se pudo abrir el resultado", Toast.LENGTH_SHORT).show()
        loadResults()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val CONTACT_PERMISSION = 1
        val marks = Regex("\\p{M}+")

        fun normalize(text: String): String = Normalizer.normalize(text.lowercase(Locale.ROOT),
            Normalizer.Form.NFD).replace(marks, "")
    }
}
