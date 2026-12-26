package io.github.l3utterfishlab.gesturezap

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Random

/**
 * Temporary development tool: asks for letters and stores how they were drawn, to be shared by hand.
 * It never reads contacts, applications or searches. Opened with a long press on the title.
 */
class DiagnosticActivity : Activity() {
    private val accent = 0xfff7931a.toInt()
    private val surface = 0xff262626.toInt()
    private val samples = mutableListOf<JSONObject>()
    private val progress by lazy { File(filesDir, "samples.jsonl") }
    private lateinit var title: TextView
    private lateinit var result: TextView
    private lateinit var pad: GesturePad

    // Five shuffled rounds. The fixed seeds keep the order when the screen is reopened.
    private val order = (0 until ROUNDS).flatMap { LetterRecognizer.LETTERS.toList().shuffled(Random(it.toLong())) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff151515.toInt())
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(dp(12) + safe.left, dp(12) + safe.top, dp(12) + safe.right, dp(8) + safe.bottom)
            } else {
                view.setPadding(dp(12), dp(12), dp(12), dp(8))
            }
            insets
        }
        setContentView(root)
        title = label(28, accent)
        result = label(16, 0xffb7b7b7.toInt()).apply { minLines = 2 }
        root.addView(title)
        root.addView(result)
        pad = GesturePad(this, onLetter = {}, onEdit = {}, onCapture = ::store).apply {
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadius = dp(12).toFloat()
            }
        }
        root.addView(pad, LinearLayout.LayoutParams(-1, 0, 1f))
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
        controls.addView(button(getString(R.string.diagnostic_repeat)) {
            pad.clear()
            if (samples.isNotEmpty()) {
                samples.removeAt(samples.lastIndex)
                save()
                result.setText(R.string.diagnostic_repeat_done)
                showNext()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(button(getString(R.string.diagnostic_restart)) {
            AlertDialog.Builder(this).setMessage(getString(R.string.diagnostic_restart_question, samples.size))
                .setNegativeButton(R.string.diagnostic_no, null)
                .setPositiveButton(R.string.diagnostic_delete) { _, _ ->
                    pad.clear()
                    samples.clear()
                    save()
                    result.text = ""
                    showNext()
                }.show()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(button(getString(R.string.diagnostic_share)) { share() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(controls)

        if (progress.exists()) progress.readLines().mapNotNullTo(samples) { runCatching { JSONObject(it) }.getOrNull() }
        result.setText(R.string.diagnostic_intro)
        showNext()
    }

    private fun showNext() {
        val next = order.getOrNull(samples.size)
        title.text = if (next != null) {
            getString(R.string.diagnostic_draw, next.toString(), samples.size + 1, order.size)
        } else {
            val right = samples.count { it.getString("esperada") == it.getString("reconocida") }
            getString(R.string.diagnostic_finished, right, samples.size)
        }
    }

    private fun store(capture: GesturePad.Capture) {
        val expected = order.getOrNull(samples.size) ?: return
        val start = capture.strokes.first().first().time
        val density = resources.displayMetrics.density
        val ranking = capture.result?.ranking.orEmpty().take(5)
        val recognized = when (capture.edit) {
            GesturePad.Edit.SPACE -> "ESPACIO"
            GesturePad.Edit.BACKSPACE -> "BORRAR"
            null -> capture.result?.letter?.toString() ?: "NINGUNA"
        }
        samples += JSONObject()
            .put("esperada", expected.toString())
            .put("reconocida", recognized)
            .put("cortada", capture.split)
            .put("candidatas", JSONObject().apply {
                for ((letter, score) in ranking) put(letter.toString(), Math.round(score * 1000) / 1000.0)
            })
            // Each point is x and y in density-independent pixels and milliseconds since the first touch.
            .put("trazos", JSONArray(capture.strokes.map { stroke ->
                JSONArray(stroke.flatMap {
                    listOf(Math.round(it.x / density * 10) / 10.0, Math.round(it.y / density * 10) / 10.0, it.time - start)
                })
            }))
        save()
        val mark = if (recognized == expected.toString()) "✓" else "✗"
        val scores = ranking.take(3).joinToString("   ") { (letter, score) -> "$letter ${Math.round(score * 100)} %" }
        val warning = if (capture.split) "\n" + getString(R.string.diagnostic_split) else ""
        val shown = when (recognized) {
            "ESPACIO" -> getString(R.string.diagnostic_space)
            "BORRAR" -> getString(R.string.diagnostic_erase)
            "NINGUNA" -> getString(R.string.diagnostic_none)
            else -> recognized
        }
        result.text = "$mark ${getString(R.string.diagnostic_result, expected.toString(), shown)}\n$scores$warning"
        showNext()
    }

    private fun save() = progress.writeText(samples.joinToString("") { "$it\n" })

    private fun share() {
        if (samples.isEmpty()) return
        val metrics = resources.displayMetrics
        val report = JSONObject()
            .put("version", packageManager.getPackageInfo(packageName, 0).versionName)
            .put("android", Build.VERSION.SDK_INT)
            .put("modelo", Build.MODEL)
            .put("pantalla", "${metrics.widthPixels}x${metrics.heightPixels}@${metrics.density}")
            .put("muestras", JSONArray(samples))
        SamplesProvider.file(this).writeText(report.toString())
        val uri = Uri.parse("content://$packageName.samples/${SamplesProvider.NAME}")
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, getString(R.string.diagnostic_share_title)))
    }

    private fun label(size: Int, color: Int) = TextView(this).apply {
        textSize = size.toFloat()
        setTextColor(color)
        setPadding(0, 0, 0, dp(6))
    }

    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        backgroundTintList = ColorStateList.valueOf(surface)
        setTextColor(accent)
        setOnClickListener { action() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val ROUNDS = 5
    }
}