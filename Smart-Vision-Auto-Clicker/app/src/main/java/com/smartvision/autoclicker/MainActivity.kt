package com.smartvision.autoclicker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("smart_vision", MODE_PRIVATE) }
    private lateinit var target: EditText
    private lateinit var packageNameField: EditText
    private lateinit var status: TextView
    private lateinit var mode: RadioGroup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 28)
        }
        root.addView(TextView(this).apply {
            text = "Smart Vision Auto Clicker"
            textSize = 24f
        })
        root.addView(TextView(this).apply {
            text = "প্রথম ধাপ: স্ক্রিনের অ্যাক্সেসিবল বাটন/লেখার নাম দিয়ে টার্গেট শেখান।"
            textSize = 15f
            setPadding(0, 12, 0, 12)
        })
        target = EditText(this).apply {
            hint = "টার্গেটের সঠিক লেখা (যেমন Continue)"
            setSingleLine(true)
            setText(prefs.getString("target_text", ""))
        }
        root.addView(target, match())
        root.addView(TextView(this).apply { text = "Single App Mode-এর জন্য অ্যাপের package name (All Apps হলে ফাঁকা রাখুন)" })
        packageNameField = EditText(this).apply {
            hint = "যেমন com.example.app"
            setSingleLine(true)
            setText(prefs.getString("target_package", ""))
        }
        root.addView(packageNameField, match())
        mode = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            addView(RadioButton(this@MainActivity).apply { id = 1; text = "All Apps Mode" })
            addView(RadioButton(this@MainActivity).apply { id = 2; text = "Single App Mode" })
            check(if (prefs.getBoolean("single_app", false)) 2 else 1)
        }
        root.addView(mode)
        root.addView(Button(this).apply {
            text = "Save Target"
            setOnClickListener {
                val label = target.text.toString().trim()
                if (label.isBlank()) { toast("টার্গেটের লেখা লিখুন"); return@setOnClickListener }
                val single = mode.checkedRadioButtonId == 2
                val pkg = packageNameField.text.toString().trim()
                if (single && pkg.isBlank()) { toast("Single App Mode-এর package name দিন"); return@setOnClickListener }
                prefs.edit().putString("target_text", label)
                    .putString("target_package", pkg)
                    .putBoolean("single_app", single).apply()
                toast("টার্গেট সংরক্ষণ হয়েছে")
                refresh()
            }
        }, match())
        root.addView(Button(this).apply {
            text = "Open Accessibility Settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }, match())
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.addView(controlButton("Start") { setRunning(true, false) }, weight())
        controls.addView(controlButton("Pause") { setRunning(false, true) }, weight())
        controls.addView(controlButton("Resume") { setRunning(true, false) }, weight())
        controls.addView(controlButton("Stop") { setRunning(false, false) }, weight())
        root.addView(controls, match())
        status = TextView(this).apply { textSize = 14f; setPadding(0, 18, 0, 0) }
        root.addView(status)
        root.addView(TextView(this).apply {
            text = "নিরাপত্তা: কেবল সংরক্ষিত লেখা হুবহু মিলে গেলে ক্লিক হবে। ভুল হলে Stop চাপুন। Android-এর অনুমতি ও ব্যাকগ্রাউন্ড সীমাবদ্ধতা প্রযোজ্য।"
            textSize = 13f
            setPadding(0, 18, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
        refresh()
    }

    private fun setRunning(running: Boolean, paused: Boolean) {
        prefs.edit().putBoolean("running", running).putBoolean("paused", paused).apply()
        refresh()
    }

    private fun refresh() {
        val running = prefs.getBoolean("running", false)
        val paused = prefs.getBoolean("paused", false)
        status.text = "অবস্থা: " + when { running -> "চালু"; paused -> "Pause"; else -> "বন্ধ" } +
            "\nসংরক্ষিত টার্গেট: " + (prefs.getString("target_text", "").takeUnless { it.isNullOrBlank() } ?: "নেই")
    }

    private fun controlButton(label: String, action: () -> Unit) = Button(this).apply { text = label; setOnClickListener { action() } }
    private fun match() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun weight() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
