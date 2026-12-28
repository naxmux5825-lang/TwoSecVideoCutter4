package com.smartvision.autoclicker
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("smart_vision", MODE_PRIVATE) }
    private lateinit var target: EditText
    private lateinit var packagePicker: Spinner
    private lateinit var status: TextView
    private lateinit var mode: RadioGroup
    private var apps: List<AppChoice> = emptyList()
    data class AppChoice(val label: String, val packageName: String) {
        override fun toString() = "$label  ($packageName)"
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28,36,28,28) }
        root.addView(TextView(this).apply { text="Smart Vision Auto Clicker"; textSize=24f })
        root.addView(TextView(this).apply { text="টার্গেটের লেখা লিখুন অথবা Teach Location দিয়ে স্ক্রিনে একটি জায়গা শেখান।"; textSize=15f; setPadding(0,12,0,12) })
        target = EditText(this).apply { hint="টার্গেটের সঠিক লেখা (যেমন Continue)"; setSingleLine(true); setText(prefs.getString("target_text","")) }
        root.addView(target, match())
        root.addView(TextView(this).apply { text="Single App Mode-এর অ্যাপ নির্বাচন করুন"; setPadding(0,12,0,4) })
        packagePicker = Spinner(this)
        apps = loadLaunchableApps()
        packagePicker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, apps)
        val selected = apps.indexOfFirst { it.packageName == prefs.getString("target_package","") }
        if (selected >= 0) packagePicker.setSelection(selected)
        root.addView(packagePicker, match())
        mode = RadioGroup(this).apply {
            orientation=RadioGroup.VERTICAL
            addView(RadioButton(this@MainActivity).apply { id=1; text="All Apps Mode" })
            addView(RadioButton(this@MainActivity).apply { id=2; text="Single App Mode" })
            check(if (prefs.getBoolean("single_app",false)) 2 else 1)
        }
        root.addView(mode)
        root.addView(Button(this).apply {
            text="Save Text Target"
            setOnClickListener {
                val label=target.text.toString().trim()
                if (label.isBlank()) { toast("টার্গেটের সঠিক লেখা দিন"); return@setOnClickListener }
                val single=mode.checkedRadioButtonId==2
                val selectedApp=apps.getOrNull(packagePicker.selectedItemPosition)
                if (single && selectedApp==null) { toast("একটি অ্যাপ নির্বাচন করুন"); return@setOnClickListener }
                prefs.edit().putString("target_text",label).putString("target_package",selectedApp?.packageName.orEmpty()).putBoolean("single_app",single).apply()
                toast("টেক্সট টার্গেট সংরক্ষিত"); refresh()
            }
        },match())
        root.addView(Button(this).apply {
            text="Teach Location (স্ক্রিনে ট্যাপ করুন)"
            setOnClickListener {
                prefs.edit().putBoolean("teach_pending",true).apply()
                toast("এখন টার্গেট অ্যাপ খুলুন, তারপর যে জায়গাটি শেখাতে চান সেখানে একবার ট্যাপ করুন।")
                refresh()
            }
        },match())
        root.addView(Button(this).apply { text="Open Accessibility Settings"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },match())
        val controls=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        controls.addView(controlButton("Start") { setRunning(true,false) },weight())
        controls.addView(controlButton("Pause") { setRunning(false,true) },weight())
        controls.addView(controlButton("Resume") { setRunning(true,false) },weight())
        controls.addView(controlButton("Stop") { prefs.edit().putBoolean("teach_pending",false).apply(); setRunning(false,false) },weight())
        root.addView(controls,match())
        status=TextView(this).apply { textSize=14f; setPadding(0,18,0,0) }
        root.addView(status)
        root.addView(TextView(this).apply {
            text="সতর্কতা: Teach Location আপাতত শুধু স্থানটি সংরক্ষণ করে; এটি এখনো স্বয়ংক্রিয় ক্লিক চালায় না। স্ক্রিন/লেআউট বদলালে শেখানো স্থানও সরে যেতে পারে। B-এর ছবি-মিল যাচাই তৈরি না হওয়া পর্যন্ত ভুল জায়গায় ক্লিক এড়াতে এই স্থান দিয়ে অটো-ক্লিক বন্ধ রাখা হয়েছে।"
            textSize=13f; setPadding(0,18,0,0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
        refresh()
    }
    private fun loadLaunchableApps(): List<AppChoice> {
        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent,PackageManager.MATCH_ALL)
            .map { AppChoice(it.loadLabel(packageManager).toString(),it.activityInfo.packageName) }
            .distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }
    private fun setRunning(running:Boolean,paused:Boolean) { prefs.edit().putBoolean("running",running).putBoolean("paused",paused).apply(); refresh() }
    private fun refresh() {
        val running=prefs.getBoolean("running",false); val paused=prefs.getBoolean("paused",false)
        val hasPoint=prefs.contains("teach_x") && prefs.contains("teach_y")
        val pointText=if(hasPoint) "সংরক্ষিত ("+prefs.getString("teach_package","অজানা অ্যাপ")+")" else "নেই"
        status.text="অবস্থা: "+when { running->"চালু"; paused->"Pause"; else->"বন্ধ" }+
            "\nসংরক্ষিত টেক্সট: "+(prefs.getString("target_text","").takeUnless { it.isNullOrBlank() } ?: "নেই")+
            "\nশেখানো স্থান: "+pointText+
            "\nমোড: "+if(prefs.getBoolean("single_app",false)) "Single App" else "All Apps"+
            if(prefs.getBoolean("teach_pending",false)) "\nঅবস্থা: টার্গেট অ্যাপে গিয়ে ট্যাপের অপেক্ষায়" else ""
    }
    private fun controlButton(label:String,action:()->Unit)=Button(this).apply { text=label; setOnClickListener { action() } }
    private fun match()=LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun weight()=LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f)
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
}