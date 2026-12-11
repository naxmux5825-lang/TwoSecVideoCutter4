package com.example.twosecvideocutter

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val pickerRequest = 41
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var progress: ProgressBar
    private lateinit var progressLabel: TextView
    private lateinit var choose: Button
    private lateinit var start: Button
    private lateinit var pause: Button
    private lateinit var resume: Button
    private lateinit var stop: Button

    @Volatile private var paused = false
    @Volatile private var stopped = false
    @Volatile private var running = false
    private val pauseLock = Object()
    private var videoUri: Uri? = null
    @Volatile private var baseName = "video"
    private val clipDurationUs = 2_000_000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(20, 38, 92)
        window.navigationBarColor = Color.rgb(20, 38, 92)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.rgb(244, 247, 255)) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(20, 24, 20, 28)
        }
        scroll.addView(root)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(22, 26, 22, 24)
            background = rounded(intArrayOf(Color.rgb(26, 54, 130), Color.rgb(91, 64, 190)), 26)
        }
        val logo = TextView(this).apply {
            text = "2s"
            textSize = 34f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            gravity = Gravity.CENTER
            background = rounded(intArrayOf(Color.rgb(22, 190, 205), Color.rgb(71, 112, 245)), 22)
            layoutParams = LinearLayout.LayoutParams(88, 76).apply { bottomMargin = 12 }
        }
        header.addView(logo)
        header.addView(TextView(this).apply {
            text = "2 Sec Video Cutter"
            textSize = 26f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
        })
        header.addView(TextView(this).apply {
            text = "প্রতিটি ক্লিপ ঠিক ২ সেকেন্ডে কাটুন"
            textSize = 15f
            setTextColor(Color.rgb(226, 233, 255))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 0)
        })
        root.addView(header, fullWidth())

        choose = Button(this).apply {
            text = "▶  ভিডিও নির্বাচন করুন"
            isAllCaps = false
            textSize = 17f
            setTextColor(Color.WHITE)
            background = rounded(intArrayOf(Color.rgb(17, 158, 184), Color.rgb(20, 119, 190)), 16)
            setPadding(12, 8, 12, 8)
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "video/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(intent, pickerRequest)
            }
        }
        root.addView(choose, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 58).apply { topMargin = 18 })

        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 14)
            background = rounded(intArrayOf(Color.WHITE, Color.WHITE), 18, Color.rgb(222, 229, 245))
        }
        details = TextView(this).apply {
            text = "এখনো কোনো ভিডিও নির্বাচন করা হয়নি।"
            textSize = 15f
            setTextColor(Color.rgb(44, 55, 82))
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 10)
        }
        infoCard.addView(details)
        infoCard.addView(TextView(this).apply {
            text = "⏱  প্রতি ক্লিপ: ২.০০ সেকেন্ড\nশেষের অসম্পূর্ণ অংশ বাদ যাবে"
            textSize = 15f
            setTextColor(Color.rgb(38, 91, 160))
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 8, 0, 4)
        })
        root.addView(infoCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 })

        val progressCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 14)
            background = rounded(intArrayOf(Color.WHITE, Color.WHITE), 18, Color.rgb(222, 229, 245))
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(22, 166, 190))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(226, 233, 246))
            visibility = View.GONE
        }
        progressCard.addView(progress, fullWidth())
        progressLabel = TextView(this).apply {
            text = "0%  •  0 / 0 ক্লিপ"
            textSize = 14f
            setTextColor(Color.rgb(68, 80, 111))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 4)
        }
        progressCard.addView(progressLabel)
        status = TextView(this).apply {
            text = "ভিডিও নির্বাচন করে কাটিং শুরু করুন।"
            textSize = 14f
            setTextColor(Color.rgb(75, 87, 117))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 2)
        }
        progressCard.addView(status)
        root.addView(progressCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 })

        start = makeButton("✂  ক্লিপ কাটা শুরু করুন", intArrayOf(Color.rgb(38, 166, 112), Color.rgb(18, 139, 103)))
        start.isClickable = false
        start.setOnClickListener { beginCutting() }
        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        pause = makeButton("Ⅱ  বিরতি", intArrayOf(Color.rgb(239, 166, 52), Color.rgb(218, 126, 31)))
        pause.isClickable = false
        pause.setOnClickListener { pauseCutting() }
        resume = makeButton("▶  আবার চালু", intArrayOf(Color.rgb(65, 126, 225), Color.rgb(64, 88, 190)))
        resume.isClickable = false
        resume.setOnClickListener { resumeCutting() }
        controlRow.addView(pause, LinearLayout.LayoutParams(0, 58, 1f).apply { marginEnd = 6 })
        controlRow.addView(resume, LinearLayout.LayoutParams(0, 58, 1f).apply { marginStart = 6 })
        stop = makeButton("■  কাজ বন্ধ করুন", intArrayOf(Color.rgb(215, 65, 83), Color.rgb(174, 45, 73)))
        stop.isClickable = false
        stop.setOnClickListener { stopCutting() }
        root.addView(start, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 60).apply { topMargin = 16 })
        root.addView(controlRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 58).apply { topMargin = 10 })
        root.addView(stop, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 58).apply { topMargin = 10 })
        root.addView(TextView(this).apply {
            text = "ভিডিও Re-encode হবে, তাই সময় লাগতে পারে। কাজ চলার সময় অ্যাপ খোলা রাখুন এবং পর্যাপ্ত স্টোরেজ রাখুন।"
            textSize = 12f
            setTextColor(Color.rgb(112, 121, 145))
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 0)
        })
        setContentView(scroll)
    }

    private fun rounded(colors: IntArray, radiusDp: Int, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
            cornerRadius = radiusDp * resources.displayMetrics.density
            if (strokeColor != null) setStroke((1 * resources.displayMetrics.density).toInt(), strokeColor)
        }

    private fun makeButton(title: String, colors: IntArray) = Button(this).apply {
        text = title
        isAllCaps = false
        textSize = 15f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = true
        minHeight = 56
        minimumHeight = 56
        minWidth = 0
        minimumWidth = 0
        setPadding(10, 10, 10, 10)
        setTextColor(android.content.res.ColorStateList.valueOf(Color.WHITE))
        backgroundTintList = null
        background = rounded(colors, 17)
        elevation = 3f * resources.displayMetrics.density
        alpha = 1f
    }

    private fun fullWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    @Deprecated("Kept for compatibility with the document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickerRequest || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) { }
        videoUri = uri
        baseName = displayName(uri).substringBeforeLast('.', "video").ifBlank { "video" }
        updateVideoInfo()
        start.isClickable = true
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0) ?: "video"
        }
        return "video"
    }

    private fun durationUs(uri: Uri): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(this, uri, null)
            (0 until extractor.trackCount).mapNotNull { index ->
                try { extractor.getTrackFormat(index).getLong(MediaFormat.KEY_DURATION) }
                catch (_: Exception) { null }
            }.maxOrNull() ?: 0L
        } finally {
            extractor.release()
        }
    }

    private fun updateVideoInfo() {
        val uri = videoUri ?: return
        try {
            val duration = durationUs(uri)
            val total = (duration / clipDurationUs).toInt()
            details.text = "ভিডিও: ${displayName(uri)}\nদৈর্ঘ্য: ${timeText(duration / 1_000_000.0)}\nতৈরি হবে: $total টি ক্লিপ"
            status.text = if (total > 0) "প্রস্তুত। শুরু করতে চাপুন।" else "ভিডিওটি ২ সেকেন্ডের চেয়ে ছোট।"
        } catch (e: Exception) {
            status.text = "ভিডিও পড়তে সমস্যা: ${e.message}"
        }
    }

    private fun beginCutting() {
        val uri = videoUri ?: return
        if (running) return
        paused = false
        stopped = false
        running = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setBusy(true)
        progress.visibility = View.VISIBLE
        progress.progress = 0
        progressLabel.text = "0% • 0 ক্লিপ"
        status.text = "ভিডিও প্রসেস শুরু হচ্ছে…"
        worker.execute {
            val startedAt = System.currentTimeMillis()
            var made = 0
            var total = 0
            try {
                val duration = durationUs(uri)
                total = (duration / clipDurationUs).toInt()
                check(total > 0) { "ভিডিওটি ২ সেকেন্ডের চেয়ে ছোট" }
                for (index in 0 until total) {
                    waitWhilePaused()
                    if (stopped) break
                    val fromMs = index * 2_000L
                    val toMs = fromMs + 2_000L
                    exportExactClip(uri, fromMs, toMs, index + 1)
                    made++
                    val percent = (made * 100.0 / total).roundToInt()
                    val elapsed = (System.currentTimeMillis() - startedAt) / 1000.0
                    runOnUiThread {
                        progress.progress = percent
                        progressLabel.text = "$percent% • $made / $total ক্লিপ"
                        status.text = "তৈরি হয়েছে: $made টি\nবাকি: ${total - made} টি\nসময়: ${timeText(elapsed)}"
                    }
                }
                runOnUiThread {
                    status.text = when {
                        stopped -> "থামানো হয়েছে। $made টি ক্লিপ সেভ হয়েছে।"
                        made == total -> "সম্পন্ন! $made টি ক্লিপ Movies/2SecVideoCutter ফোল্ডারে সেভ হয়েছে।"
                        else -> "কাজ শেষ হয়নি। $made টি ক্লিপ সেভ হয়েছে।"
                    }
                    finishJob()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "সমস্যা: ${e.message ?: "ভিডিও প্রসেস করা যায়নি"}"
                    finishJob()
                }
            }
        }
    }

    private fun exportExactClip(uri: Uri, fromMs: Long, toMs: Long, number: Int) {
        val temp = File.createTempFile("clip_${number}_", ".mp4", cacheDir)
        temp.delete()
        val latch = CountDownLatch(1)
        var exportError: ExportException? = null
        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(fromMs)
                    .setEndPositionMs(toMs)
                    .build()
            )
            .build()
        val startedLatch = CountDownLatch(1)
        val transformerRef = java.util.concurrent.atomic.AtomicReference<Transformer?>(null)
        var startError: Exception? = null
        try {
            // Media3 Transformer must be created and controlled on the app (main) thread.
            runOnUiThread {
                try {
                    val transformer = Transformer.Builder(this)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                latch.countDown()
                            }
                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                exportError = exportException
                                latch.countDown()
                            }
                        })
                        .build()
                    transformerRef.set(transformer)
                    transformer.start(mediaItem, temp.absolutePath)
                } catch (e: Exception) {
                    startError = e
                } finally {
                    startedLatch.countDown()
                }
            }
            check(startedLatch.await(30, TimeUnit.SECONDS)) { "Transformer শুরু হতে সময় শেষ হয়েছে" }
            startError?.let { throw it }
            while (!latch.await(500, TimeUnit.MILLISECONDS)) {
                if (stopped) {
                    runOnUiThread { transformerRef.get()?.cancel() }
                }
            }
            exportError?.let { throw IllegalStateException("ক্লিপ $number তৈরি হয়নি: ${it.message}", it) }
            check(temp.exists() && temp.length() > 0L) { "ক্লিপ $number-এর আউটপুট পাওয়া যায়নি" }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "${baseName}_${number.toString().padStart(5, '0')}.mp4")
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/2SecVideoCutter")
            }
            val outputUri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("ফোনে আউটপুট ফাইল তৈরি করা যায়নি")
            try {
                contentResolver.openOutputStream(outputUri, "w")!!.use { out ->
                    FileInputStream(temp).use { input -> input.copyTo(out) }
                }
            } catch (e: Exception) {
                contentResolver.delete(outputUri, null, null)
                throw e
            }
        } finally {
            temp.delete()
        }
    }

    private fun waitWhilePaused() {
        synchronized(pauseLock) {
            while (paused && !stopped) pauseLock.wait()
        }
    }

    private fun pauseCutting() {
        if (!running) return
        paused = true
        pause.isEnabled = false
        resume.isClickable = true
        status.text = "বর্তমান ক্লিপ শেষ হলে Pause হবে।"
    }

    private fun resumeCutting() {
        synchronized(pauseLock) {
            paused = false
            pauseLock.notifyAll()
        }
        pause.isClickable = true
        resume.isEnabled = false
    }

    private fun stopCutting() {
        stopped = true
        synchronized(pauseLock) {
            paused = false
            pauseLock.notifyAll()
        }
        stop.isEnabled = false
        status.text = "বর্তমান ক্লিপ শেষ হলে কাজ থামবে…"
    }

    private fun setBusy(busy: Boolean) {
        // Keep controls visually enabled so Android does not fade their labels.
        choose.isClickable = !busy
        start.isClickable = !busy && videoUri != null
        pause.isClickable = busy && !paused
        resume.isClickable = busy && paused
        stop.isClickable = busy
        listOf(choose, start, pause, resume, stop).forEach { it.alpha = 1f }
    }

    private fun finishJob() {
        running = false
        paused = false
        setBusy(false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun timeText(seconds: Double): String {
        val value = max(0, seconds.roundToInt())
        val hours = value / 3600
        val minutes = (value % 3600) / 60
        val secs = value % 60
        return if (hours > 0) "%02d:%02d:%02d".format(hours, minutes, secs)
        else "%02d:%02d".format(minutes, secs)
    }

    override fun onDestroy() {
        synchronized(pauseLock) {
            stopped = true
            paused = false
            pauseLock.notifyAll()
        }
        worker.shutdownNow()
        super.onDestroy()
    }
}
